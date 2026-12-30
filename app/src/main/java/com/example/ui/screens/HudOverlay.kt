package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.game.GameConfig
import com.example.game.GameHudSnapshot
import com.example.ui.components.ActionIcons
import com.example.ui.components.AltitudeMeterCard
import com.example.ui.components.CompassBar
import com.example.ui.components.CrosshairOverlay
import com.example.ui.components.DamageNumbersLayer
import com.example.ui.components.HitMarkerOverlay
import com.example.ui.components.HurtArcOverlay
import com.example.ui.components.MinimapCard
import com.example.ui.components.PickupLabelsLayer
import com.example.ui.components.ScopeOverlay
import com.example.ui.components.TacticalChip
import com.example.ui.components.VirtualJoystickOverlay
import com.example.ui.theme.Amber
import com.example.ui.theme.Cyan
import com.example.ui.theme.Emerald
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.Foreground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.OnAmber
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBlue
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlass
import com.example.ui.theme.TacticalGlassStrong
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalRedDark
import com.example.ui.theme.TacticalRedLight
import kotlin.math.roundToInt

@Composable
fun HudOverlay(
    hud: GameHudSnapshot,
    config: GameConfig,
    onOpenSettings: () -> Unit,
    onPause: () -> Unit,
    onOpenBag: () -> Unit,
    onUseMed: () -> Unit,
    onThrowFrag: () -> Unit,
    onToggleVehicle: () -> Unit,
    onSelectSlot: (Int) -> Unit,
    onJump: () -> Unit,
    onReload: () -> Unit,
    onToggleScope: () -> Unit,
    onToggleCrouch: () -> Unit,
    onEmote: () -> Unit,
    onSetFiring: (Boolean) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onDismissTutorial: () -> Unit,
    onToggleFreeCam: () -> Unit,
    onCycleFreeCamSpeed: () -> Unit,
    onSetFreeCamAlt: (Float) -> Unit,
    onOpenDevMap: () -> Unit,
    onDropPlayerAtCam: () -> Unit,
    showDevTools: Boolean = BuildConfig.DEBUG,
    onSetDiving: (Boolean) -> Unit = {},
) {
    val hudLayout = config.hudLayout.clamped()
    val onHapticTap = rememberActionHaptic()
    // Fullscreen un-padded combat feedback layers
    if (!hud.freeCamEnabled) {
        ScopeOverlay(visible = hud.scoped, label = hud.scopeLabel)
        CrosshairOverlay(
            spread = hud.spread,
            visible = !hud.scoped && !hud.inVehicle && !hud.inPlane && !hud.parachuting,
        )
        HitMarkerOverlay(kind = hud.hitMarker, alpha = hud.hitMarkerAlpha)
        HurtArcOverlay(alpha = hud.hurtAlpha, angleDeg = hud.hurtAngleDeg)
        PickupLabelsLayer(hud = hud)
        DamageNumbersLayer(hud = hud)
    }
    VirtualJoystickOverlay(hud = hud)

    // Safe-area HUD chrome
    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Top-Left: ALIVE / KILLS / ZONE / Kill feed
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TacticalChip(text = stringResource(R.string.hud_alive_fmt, hud.alive))
                TacticalChip(
                    text = stringResource(R.string.hud_kills_fmt, hud.kills),
                    textColor = Amber,
                    borderColor = TacticalRed.copy(alpha = 0.65f),
                )
            }
            TacticalChip(
                text = if (hud.zoneShrinking) {
                    stringResource(R.string.hud_storm_fmt, hud.zoneSecondsLeft)
                } else {
                    stringResource(R.string.hud_zone_fmt, hud.zonePhase, hud.zoneSecondsLeft)
                },
                textColor = if (hud.zoneShrinking) Color.White else Cyan,
                borderColor = if (hud.zoneShrinking) Color.White.copy(alpha = 0.6f) else Cyan.copy(alpha = 0.55f),
                backgroundColor = if (hud.zoneShrinking) TacticalRed.copy(alpha = 0.85f) else TacticalGlass,
            )
            // Developer Free-Cam & Teleport triggers (debug builds only)
            if (showDevTools) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DevHudPill(
                        label = stringResource(if (hud.freeCamEnabled) R.string.dev_exit_cam else R.string.dev_free_cam),
                        active = hud.freeCamEnabled,
                        activeColor = Cyan,
                        contentDesc = stringResource(R.string.cd_dev_free_cam),
                        testTag = "btn_dev_freecam",
                        onClick = onToggleFreeCam,
                    )
                    DevHudPill(
                        label = stringResource(R.string.dev_tp_map),
                        active = false,
                        activeColor = Amber,
                        contentDesc = stringResource(R.string.cd_dev_tp_map),
                        testTag = "btn_dev_teleport",
                        onClick = onOpenDevMap,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                hud.feed.forEach { entry ->
                    Surface(
                        color = if (entry.involvesPlayer) Amber.copy(alpha = 0.25f) else Color(0xB808100D),
                        shape = RoundedCornerShape(6.dp),
                        border = if (entry.involvesPlayer) BorderStroke(1.dp, Amber) else null,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = entry.killer,
                                color = Color.White,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                            Text(
                                text = "[${if (entry.headshot) "HS " else ""}${entry.weapon}]",
                                color = Amber,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                            Text(
                                text = entry.victim,
                                color = Muted,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                        }
                    }
                }
            }
        }

        // Top-Center: Compass, Free-Cam Telemetry, Banner, Toast
        Column(
            modifier = Modifier.align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            CompassBar(headingDeg = hud.headingDeg, safeZoneBearingDeg = hud.safeZoneBearingDeg)
            if (hud.freeCamEnabled) {
                val spdTxt = when (hud.freeCamSpeedIdx) {
                    0 -> "1X"
                    1 -> "3X"
                    else -> "8X"
                }
                TacticalChip(
                    text = "CAM X:${hud.freeCamX.roundToInt()} Y:${hud.freeCamY.roundToInt()} Z:${hud.freeCamZ.roundToInt()} · $spdTxt",
                    textColor = Cyan,
                    borderColor = Cyan.copy(alpha = 0.7f),
                )
            }
            hud.banner?.let { msg ->
                Surface(
                    color = Amber.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = msg,
                        color = OnAmber,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 3.dp),
                    )
                }
            }
            hud.toast?.let { msg ->
                Surface(
                    color = TacticalGlassStrong,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, TacticalBorder),
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Top-Right: Minimap (tap to open Teleport Map in debug builds) + Settings / Pause
        Column(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val cdTpMap = stringResource(R.string.cd_dev_tp_map)
            MinimapCard(
                hud = hud,
                modifier = if (showDevTools) {
                    Modifier
                        .clickable(onClick = onOpenDevMap)
                        .semantics { contentDescription = cdTpMap }
                        .testTag("hud_minimap_tp")
                } else {
                    Modifier.testTag("hud_minimap")
                },
            )
            val cdSettings = stringResource(R.string.cd_settings)
            val cdPause = stringResource(R.string.cd_pause)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = TacticalGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSettings)
                        .semantics { contentDescription = cdSettings }
                        .testTag("hud_settings_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Surface(
                    color = TacticalGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalBorder),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onPause)
                        .semantics { contentDescription = cdPause }
                        .testTag("hud_pause_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        if (showDevTools && hud.freeCamEnabled) {
            // Bottom-Center: Free-Cam Speed / Drop Player / Teleport Map controls
            val spdLabel = when (hud.freeCamSpeedIdx) {
                0 -> "SPD 1X"
                1 -> "SPD 3X"
                else -> "SPD 8X"
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.dev_fly_hint),
                    color = Color.White.copy(alpha = 0.78f),
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DevHudPill(
                        label = spdLabel,
                        active = true,
                        activeColor = Cyan,
                        contentDesc = stringResource(R.string.cd_dev_speed),
                        testTag = "btn_dev_speed",
                        onClick = onCycleFreeCamSpeed,
                    )
                    DevHudPill(
                        label = stringResource(R.string.dev_drop_here),
                        active = true,
                        activeColor = Amber,
                        contentDesc = stringResource(R.string.cd_dev_drop_here),
                        testTag = "btn_dev_drop_here",
                        onClick = onDropPlayerAtCam,
                    )
                    DevHudPill(
                        label = stringResource(R.string.dev_tp_map),
                        active = false,
                        activeColor = Amber,
                        contentDesc = stringResource(R.string.cd_dev_tp_map),
                        testTag = "btn_dev_teleport_bottom",
                        onClick = onOpenDevMap,
                    )
                }
            }

            // Bottom-Right: Multi-touch Hold-to-Ascend / Hold-to-Descend controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AltitudeHoldButton(
                    label = stringResource(R.string.dev_alt_up),
                    accentColor = Cyan,
                    contentDesc = stringResource(R.string.cd_dev_alt_up),
                    testTag = "btn_dev_alt_up",
                    onHold = { held -> onSetFreeCamAlt(if (held) 1f else 0f) },
                )
                AltitudeHoldButton(
                    label = stringResource(R.string.dev_alt_down),
                    accentColor = Amber,
                    contentDesc = stringResource(R.string.cd_dev_alt_down),
                    testTag = "btn_dev_alt_down",
                    onHold = { held -> onSetFreeCamAlt(if (held) -1f else 0f) },
                )
            }
        } else {
            // Bottom-Left: Utility circle buttons (hidden while inside airplane)
            if (!hud.inPlane && !hud.parachuting) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 8.dp)
                        .offset(x = hudLayout.utilityX.dp, y = hudLayout.utilityY.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleHudButton(
                        icon = ActionIcons.Bag,
                        label = stringResource(R.string.hud_bag),
                        size = 50.dp,
                        bgColor = TacticalGlass,
                        contentDesc = stringResource(R.string.cd_bag),
                        testTag = "btn_bag",
                        onHapticTap = onHapticTap,
                        onClick = onOpenBag,
                    )
                    CircleHudButton(
                        icon = ActionIcons.Med,
                        label = "${stringResource(R.string.hud_med)} ${hud.medkits}",
                        size = 50.dp,
                        bgColor = Emerald.copy(alpha = 0.80f),
                        contentDesc = stringResource(R.string.cd_med),
                        testTag = "btn_med",
                        onHapticTap = onHapticTap,
                        onClick = onUseMed,
                    )
                    CircleHudButton(
                        icon = ActionIcons.Frag,
                        label = "${stringResource(R.string.hud_frag)} ${hud.frags}",
                        size = 50.dp,
                        bgColor = Amber.copy(alpha = 0.84f),
                        textColor = OnAmber,
                        contentDesc = stringResource(R.string.cd_frag),
                        testTag = "btn_frag",
                        onHapticTap = onHapticTap,
                        onClick = onThrowFrag,
                    )
                    if (hud.inVehicle || hud.canEnterVehicle) {
                        CircleHudButton(
                            icon = if (hud.inVehicle) ActionIcons.Exit else ActionIcons.Ride,
                            label = stringResource(if (hud.inVehicle) R.string.hud_exit else R.string.hud_ride),
                            size = 54.dp,
                            bgColor = TacticalBlue.copy(alpha = 0.90f),
                            contentDesc = stringResource(R.string.cd_vehicle),
                            testTag = "btn_vehicle",
                            onHapticTap = onHapticTap,
                            onClick = onToggleVehicle,
                        )
                    }
                }
            }

        // Bottom-Center: Plane Jump OR Parachute Alt OR Speedo OR Weapons + Armor/HP bars
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(x = hudLayout.weaponsX.dp, y = hudLayout.weaponsY.dp)
                .widthIn(max = 240.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (hud.inPlane) {
                Surface(
                    color = TacticalGlass,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.8f)),
                ) {
                    Text(
                        text = stringResource(R.string.hud_drop_hint),
                        color = Amber,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                val ejectCd = stringResource(R.string.cd_eject_plane)
                Button(
                    onClick = onJump,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Amber,
                        contentColor = OnAmber,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = ejectCd }
                        .testTag("btn_eject_plane"),
                ) {
                    Text(
                        text = stringResource(R.string.hud_jump_plane),
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = 2.sp,
                    )
                }
            } else if (hud.parachuting) {
                val pillAccent = when {
                    hud.parachuteOpen -> Cyan
                    hud.isDiving -> TacticalRedLight
                    else -> Amber
                }
                Surface(
                    color = TacticalGlass,
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(if (hud.isDiving) 1.5.dp else 1.dp, pillAccent.copy(alpha = 0.90f)),
                ) {
                    val diveSuffix = if (!hud.parachuteOpen && hud.isDiving) " · ${stringResource(R.string.hud_diving)}" else ""
                    Text(
                        text = "${stringResource(R.string.hud_alt_fmt, hud.altitudeMeters)} · ${stringResource(R.string.hud_alt_speed_fmt, hud.descentSpeedMps)}$diveSuffix",
                        color = pillAccent,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                    )
                }
                val landingHint = stringResource(
                    when {
                        hud.parachuteOpen && hud.altitudeMeters < 35 -> R.string.hud_flare_hint
                        hud.parachuteOpen -> R.string.hud_chute_hint
                        else -> R.string.hud_fall_hint
                    },
                )
                Text(
                    text = landingHint,
                    color = when {
                        hud.parachuteOpen && hud.altitudeMeters < 35 -> EmeraldLight
                        hud.isDiving -> TacticalRedLight
                        else -> Color.White.copy(alpha = 0.86f)
                    },
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.9.sp,
                )
                if (!hud.parachuteOpen) {
                    val currentSetDiving by rememberUpdatedState(onSetDiving)
                    var divePressed by remember { mutableStateOf(false) }
                    DisposableEffect(Unit) {
                        onDispose { currentSetDiving(false) }
                    }
                    val diveActive = divePressed || hud.isDiving
                    val diveScale by animateFloatAsState(
                        targetValue = if (divePressed) 0.92f else 1f,
                        animationSpec = spring(
                            dampingRatio = 0.58f,
                            stiffness = Spring.StiffnessHigh,
                        ),
                        label = "dive_btn_scale",
                    )
                    val diveCd = stringResource(R.string.cd_dive)
                    val chuteCd = stringResource(R.string.cd_open_chute)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            color = if (diveActive) TacticalRed else TacticalGlassStrong,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, if (diveActive) TacticalRedLight else Amber),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .scale(diveScale)
                                .semantics { contentDescription = diveCd }
                                .testTag("btn_dive")
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        divePressed = true
                                        onHapticTap()
                                        currentSetDiving(true)
                                        try {
                                            waitForUpOrCancellation()
                                        } finally {
                                            divePressed = false
                                            currentSetDiving(false)
                                        }
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = ActionIcons.Dive,
                                    contentDescription = null,
                                    tint = if (diveActive) Color.White else Amber,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(if (diveActive) R.string.hud_diving else R.string.hud_dive),
                                    color = if (diveActive) Color.White else Amber,
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    letterSpacing = 1.4.sp,
                                )
                            }
                        }
                        Button(
                            onClick = onJump,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Cyan,
                                contentColor = OnAmber,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = chuteCd }
                                .testTag("btn_open_chute"),
                        ) {
                            Text(
                                text = stringResource(R.string.hud_open_chute),
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.4.sp,
                            )
                        }
                    }
                }
            } else if (hud.inVehicle) {
                Surface(
                    color = TacticalGlass,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.5.dp, Amber),
                ) {
                    Text(
                        text = "${hud.vehicleLabel} · ${hud.vehicleSpeedKmh} KM/H",
                        color = Amber,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            } else {
                if (hud.reloadProgress >= 0f) {
                    Box(
                        modifier = Modifier
                            .width(150.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0x99000000)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hud.reloadProgress.coerceIn(0f, 1f))
                                .background(Amber),
                        )
                    }
                }
                val firstSlot = if (hud.activeSlot == 1 && hud.slot1Name != null) 1 else 0
                val secondSlot = if (firstSlot == 0) 1 else 0
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeaponSlotChip(
                        name = if (firstSlot == 0) hud.slot0Name else (hud.slot1Name ?: hud.slot0Name),
                        ammo = if (firstSlot == 0) hud.slot0Ammo else hud.slot1Ammo,
                        reserve = hud.reserveAmmo,
                        active = hud.activeSlot == firstSlot,
                        testTag = "slot_$firstSlot",
                        onClick = { onSelectSlot(firstSlot) },
                    )
                    if (hud.slot1Name != null) {
                        WeaponSlotChip(
                            name = if (secondSlot == 0) hud.slot0Name else hud.slot1Name,
                            ammo = if (secondSlot == 0) hud.slot0Ammo else hud.slot1Ammo,
                            reserve = hud.reserveAmmo,
                            active = hud.activeSlot == secondSlot,
                            testTag = "slot_$secondSlot",
                            onClick = { onSelectSlot(secondSlot) },
                        )
                    }
                }
            }

            // Armor + HP bars (compact so center player view stays clear)
            val hpFrac = (hud.hp.toFloat() / maxOf(1, hud.maxHp)).coerceIn(0f, 1f)
            val hpColor = when {
                hpFrac > 0.55f -> EmeraldLight
                hpFrac > 0.25f -> Amber
                else -> TacticalRed
            }
            Surface(
                color = TacticalGlass,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, TacticalBorder),
                modifier = Modifier.width(164.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "V${hud.vestTier} H${hud.helmetTier}",
                            color = Muted,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            lineHeight = 10.sp,
                        )
                        Text(
                            text = "${hud.hp}/${hud.maxHp}",
                            color = Foreground,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            lineHeight = 10.sp,
                        )
                    }
                    Spacer(Modifier.height(1.5.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0x99000000)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((hud.armor / 100f).coerceIn(0f, 1f))
                                .background(TacticalBlue),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0x99000000)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(hpFrac)
                                .background(hpColor),
                        )
                    }
                }
            }
        }

        // Right-Side: Clear vertical altitude meter while in airplane or parachuting
        if (hud.inPlane || hud.parachuting) {
            AltitudeMeterCard(
                hud = hud,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp, top = 74.dp),
            )
        }

        // Bottom-Right: Combat action cluster (hidden when driving, in plane, or parachuting)
        if (!hud.inVehicle && !hud.inPlane && !hud.parachuting) {
            val clampedScale = config.hudScale.coerceIn(0.85f, 1.2f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = hudLayout.combatX.dp, y = hudLayout.combatY.dp)
                    .graphicsLayer {
                        scaleX = clampedScale
                        scaleY = clampedScale
                        transformOrigin = TransformOrigin(1f, 1f)
                    }
                    .size(width = 214.dp, height = 200.dp),
            ) {
                CircleHudButton(
                    icon = ActionIcons.Jump,
                    label = stringResource(R.string.hud_jump),
                    size = 48.dp,
                    bgColor = TacticalGlass,
                    contentDesc = stringResource(R.string.cd_jump),
                    testTag = "btn_jump",
                    onHapticTap = onHapticTap,
                    onClick = onJump,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 8.dp, top = 4.dp),
                )
                CircleHudButton(
                    icon = ActionIcons.Reload,
                    label = null,
                    size = 48.dp,
                    bgColor = TacticalGlass,
                    contentDesc = stringResource(R.string.cd_reload),
                    testTag = "btn_reload",
                    onHapticTap = onHapticTap,
                    onClick = onReload,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 76.dp, top = 14.dp),
                )
                CircleHudButton(
                    icon = ActionIcons.Scope,
                    label = stringResource(R.string.hud_scope),
                    size = 52.dp,
                    bgColor = if (hud.scoped) Amber else TacticalGlass,
                    textColor = if (hud.scoped) OnAmber else Color.White,
                    contentDesc = stringResource(R.string.cd_scope),
                    testTag = "btn_scope",
                    onHapticTap = onHapticTap,
                    onClick = onToggleScope,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 72.dp),
                )
                CircleHudButton(
                    icon = ActionIcons.Emote,
                    label = stringResource(R.string.hud_emote),
                    size = 48.dp,
                    bgColor = if (hud.emoting) Cyan else TacticalGlass,
                    textColor = if (hud.emoting) OnAmber else Color.White,
                    contentDesc = stringResource(R.string.cd_emote),
                    testTag = "btn_emote",
                    onHapticTap = onHapticTap,
                    onClick = onEmote,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp),
                )
                CircleHudButton(
                    icon = ActionIcons.Crouch,
                    label = stringResource(R.string.hud_crouch),
                    size = 48.dp,
                    bgColor = if (hud.crouch) Amber else TacticalGlass,
                    textColor = if (hud.crouch) OnAmber else Color.White,
                    contentDesc = stringResource(R.string.cd_crouch),
                    testTag = "btn_crouch",
                    onHapticTap = onHapticTap,
                    onClick = onToggleCrouch,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 24.dp, bottom = 6.dp),
                )
                FireHoldButton(
                    onSetFiring = onSetFiring,
                    onLookDelta = onLookDelta,
                    onHapticTap = onHapticTap,
                    contentDesc = stringResource(R.string.cd_fire),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .offset(x = hudLayout.fireX.dp, y = hudLayout.fireY.dp)
                        .graphicsLayer {
                            scaleX = hudLayout.fireScale
                            scaleY = hudLayout.fireScale
                        },
                )
            }
        }

        } // End normal HUD vs Free-Cam controls

        // First-match quick control hints
        if (hud.showTutorial && !hud.inVehicle && !hud.inPlane && !hud.parachuting && !hud.freeCamEnabled) {
            FirstMatchTutorialCard(
                onDismiss = onDismissTutorial,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
            )
        }
    }
}

@Composable
private fun FirstMatchTutorialCard(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = TacticalGlassStrong,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.5.dp, Amber.copy(alpha = 0.85f)),
        shadowElevation = 8.dp,
        modifier = modifier.widthIn(min = 260.dp, max = 330.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(R.string.tutorial_title),
                color = Amber,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 1.2.sp,
            )
            TutorialHintLine(stringResource(R.string.tutorial_move))
            TutorialHintLine(stringResource(R.string.tutorial_aim))
            TutorialHintLine(stringResource(R.string.tutorial_fire))
            TutorialHintLine(stringResource(R.string.tutorial_zone))
            Spacer(Modifier.height(4.dp))
            Surface(
                color = Amber,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onDismiss)
                    .testTag("tutorial_dismiss"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.btn_got_it),
                        color = OnAmber,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun TutorialHintLine(text: String) {
    Text(
        text = text,
        color = Foreground,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun WeaponSlotChip(
    name: String,
    ammo: Int,
    reserve: Int,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val cdText = stringResource(
        if (active) R.string.cd_weapon_slot_selected else R.string.cd_weapon_slot,
        name,
        ammo,
        reserve,
    )
    // Keep 48.dp minimum touch target while rendering a compact 38.dp visual chip
    Box(
        modifier = Modifier
            .widthIn(min = 78.dp)
            .heightIn(min = 48.dp)
            .semantics { contentDescription = cdText }
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = if (active) Amber.copy(alpha = 0.22f) else TacticalGlass,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) Amber else TacticalBorder),
            modifier = Modifier
                .widthIn(min = 78.dp)
                .height(38.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = ActionIcons.Bullet,
                        contentDescription = null,
                        tint = if (active) Amber else Foreground.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "$ammo / $reserve",
                        color = if (active) Color.White else Foreground.copy(alpha = 0.85f),
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 13.5.sp,
                        maxLines = 1,
                    )
                }
                Text(
                    text = name,
                    color = if (active) Amber.copy(alpha = 0.92f) else Muted,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.5.sp,
                    lineHeight = 9.5.sp,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun rememberActionHaptic(): () -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val vibrator = remember(context) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }
    return remember(view, vibrator) {
        {
            val handled = view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if (!handled && vibrator != null && vibrator.hasVibrator()) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(14L, 72))
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(14L)
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleHudButton(
    icon: ImageVector,
    label: String?,
    size: Dp,
    bgColor: Color,
    contentDesc: String,
    testTag: String,
    onHapticTap: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "hud_btn_press_$testTag",
    )
    LaunchedEffect(isPressed) {
        if (isPressed) onHapticTap()
    }

    val iconOnly = label.isNullOrEmpty()
    val iconSize = when {
        iconOnly && size >= 54.dp -> 32.dp
        iconOnly && size >= 50.dp -> 30.dp
        iconOnly -> 28.dp
        size >= 54.dp -> 23.dp
        size >= 50.dp -> 21.dp
        else -> 19.dp
    }

    // Outer Box preserves the exact unchanging touch area while the inner Surface animates cleanly
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = bgColor,
            shape = CircleShape,
            border = BorderStroke(
                width = if (isPressed) 2.5.dp else 2.dp,
                color = Color.White.copy(alpha = if (isPressed) 0.98f else 0.78f),
            ),
            shadowElevation = if (isPressed) 1.dp else 4.dp,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .indication(interactionSource, LocalIndication.current),
        ) {
            if (iconOnly) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(iconSize),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(iconSize),
                    )
                    Text(
                        text = label,
                        color = textColor,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.5.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        letterSpacing = 0.25.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun FireHoldButton(
    onSetFiring: (Boolean) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onHapticTap: () -> Unit,
    contentDesc: String,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "hud_fire_press",
    )
    val bg = if (pressed) {
        Brush.radialGradient(listOf(TacticalRed, TacticalRed))
    } else {
        Brush.radialGradient(listOf(TacticalRedLight.copy(alpha = 0.88f), TacticalRedDark.copy(alpha = 0.90f)))
    }
    // Outer Box retains full 78.dp touch/drag area while the inner visual circle animates
    Box(
        modifier = modifier
            .size(78.dp)
            .semantics { contentDescription = contentDesc }
            .testTag("btn_fire")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    onHapticTap()
                    onSetFiring(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val delta = change.positionChange()
                            if (delta.x != 0f || delta.y != 0f) {
                                onLookDelta(delta.x, delta.y)
                                change.consume()
                            }
                        }
                    } finally {
                        pressed = false
                        onSetFiring(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(CircleShape)
                .background(bg)
                .border(3.dp, Color.White.copy(alpha = if (pressed) 1f else 0.92f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ActionIcons.Fire,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun DevHudPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (active) activeColor.copy(alpha = 0.88f) else TacticalGlass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.2.dp, if (active) Color.White else activeColor.copy(alpha = 0.72f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (active) OnAmber else Color.White,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.7.sp,
            )
        }
    }
}

@Composable
private fun AltitudeHoldButton(
    label: String,
    accentColor: Color,
    contentDesc: String,
    testTag: String,
    onHold: (Boolean) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(64.dp)
            .scale(if (pressed) 0.93f else 1f)
            .clip(CircleShape)
            .background(if (pressed) accentColor.copy(alpha = 0.92f) else TacticalGlassStrong)
            .border(2.5.dp, if (pressed) Color.White else accentColor.copy(alpha = 0.88f), CircleShape)
            .semantics { contentDescription = contentDesc }
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onHold(true)
                    waitForUpOrCancellation()
                    pressed = false
                    onHold(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (pressed) OnAmber else Color.White,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.6.sp,
        )
    }
}
