package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameConfig
import com.example.game.GameHudSnapshot
import com.example.game.GraphicsQuality
import com.example.game.MatchResult
import com.example.ui.theme.Amber
import com.example.ui.theme.Foreground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.OnAmber
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceVariant
import kotlin.math.roundToInt

@Composable
private fun ModalScrim(onDismiss: () -> Unit = {}, content: @Composable () -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD1050A08))
            .clickable(enabled = false) {}
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ModalButton(
    label: String,
    selected: Boolean = false,
    textColor: Color = if (selected) OnAmber else Foreground,
    borderColor: Color = if (selected) Color.White else TacticalBorder,
    modifier: Modifier = Modifier,
    testTag: String = "",
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) Amber else Color(0xC20A1310),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = textColor,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = 0.8.sp,
            )
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(TacticalSurfaceVariant)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = Muted,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
        )
        Text(
            text = value,
            color = Foreground,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun TappableWeaponRow(
    label: String,
    value: String,
    inHand: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (inHand) Amber.copy(alpha = 0.18f) else TacticalSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        border = if (inHand) BorderStroke(1.dp, Amber) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (inHand) Amber else Muted,
                fontFamily = InterFontFamily,
                fontWeight = if (inHand) FontWeight.Bold else FontWeight.Normal,
                fontSize = 12.sp,
            )
            Text(
                text = value,
                color = if (inHand) Amber else Foreground,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
    }
}

@Composable
fun BagModal(
    hud: GameHudSnapshot,
    onSelectSlot: (Int) -> Unit,
    onUseMedkit: () -> Unit,
    onClose: () -> Unit,
) {
    ModalScrim(onDismiss = onClose) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalBorder),
            modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = stringResource(R.string.title_bag),
                    color = Amber,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = 1.6.sp,
                )
                val firstSlot = if (hud.activeSlot == 1 && hud.slot1Name != null) 1 else 0
                val secondSlot = if (firstSlot == 0) 1 else 0
                val firstName = if (firstSlot == 0) hud.slot0Name else (hud.slot1Name ?: hud.slot0Name)
                val firstAmmo = if (firstSlot == 0) hud.slot0Ammo else hud.slot1Ammo
                TappableWeaponRow(
                    label = stringResource(R.string.bag_in_hand),
                    value = "$firstName ($firstAmmo)",
                    inHand = true,
                    testTag = "bag_slot_$firstSlot",
                    onClick = {
                        onSelectSlot(firstSlot)
                        onClose()
                    },
                )
                if (hud.slot1Name != null) {
                    val secondName = if (secondSlot == 0) hud.slot0Name else hud.slot1Name
                    val secondAmmo = if (secondSlot == 0) hud.slot0Ammo else hud.slot1Ammo
                    TappableWeaponRow(
                        label = stringResource(R.string.bag_slung),
                        value = "$secondName ($secondAmmo)",
                        inHand = false,
                        testTag = "bag_slot_$secondSlot",
                        onClick = {
                            onSelectSlot(secondSlot)
                            onClose()
                        },
                    )
                } else {
                    KeyValueRow(stringResource(R.string.bag_slung), stringResource(R.string.empty_slot))
                }
                KeyValueRow(stringResource(R.string.bag_reserve), hud.reserveAmmo.toString())
                KeyValueRow(stringResource(R.string.bag_armor), "V${hud.vestTier} H${hud.helmetTier}")
                KeyValueRow(stringResource(R.string.bag_medkits), hud.medkits.toString())
                KeyValueRow(stringResource(R.string.bag_frags), hud.frags.toString())
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModalButton(
                        label = stringResource(R.string.btn_use_medkit),
                        selected = true,
                        modifier = Modifier.weight(1f),
                        testTag = "bag_use_med",
                        onClick = onUseMedkit,
                    )
                    ModalButton(
                        label = stringResource(R.string.btn_close),
                        modifier = Modifier.weight(1f),
                        testTag = "bag_close",
                        onClick = onClose,
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsModal(
    config: GameConfig,
    onCancel: () -> Unit,
    onSave: (GameConfig) -> Unit,
    onEditHud: () -> Unit,
) {
    var name by remember(config) { mutableStateOf(config.name) }
    var fpp by remember(config) { mutableStateOf(config.fpp) }
    var sensPct by remember(config) { mutableFloatStateOf((config.sens * 100f).roundToInt().toFloat()) }
    var hudPct by remember(config) { mutableFloatStateOf((config.hudScale * 100f).roundToInt().toFloat()) }
    var snd by remember(config) { mutableStateOf(config.snd) }
    var masterPct by remember(config) { mutableFloatStateOf((config.masterVol * 100f).roundToInt().toFloat()) }
    var sfxPct by remember(config) { mutableFloatStateOf((config.sfxVol * 100f).roundToInt().toFloat()) }
    var ambientPct by remember(config) { mutableFloatStateOf((config.ambientVol * 100f).roundToInt().toFloat()) }
    var aim by remember(config) { mutableStateOf(config.aimAssist) }
    var gfx by remember(config) { mutableStateOf(config.graphicsQuality) }

    ModalScrim(onDismiss = onCancel) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalBorder),
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.title_settings),
                    color = Amber,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = 1.6.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 14) name = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_callsign), color = Muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Foreground,
                            unfocusedTextColor = Foreground,
                            focusedBorderColor = Amber,
                            unfocusedBorderColor = TacticalBorder,
                            focusedContainerColor = Color(0x73000000),
                            unfocusedContainerColor = Color(0x73000000),
                        ),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.weight(1.4f).testTag("settings_name_input"),
                    )
                    ModalButton(
                        label = stringResource(R.string.cam_tpp),
                        selected = !fpp,
                        testTag = "settings_tpp",
                        onClick = { fpp = false },
                    )
                    ModalButton(
                        label = stringResource(R.string.cam_fpp),
                        selected = fpp,
                        testTag = "settings_fpp",
                        onClick = { fpp = true },
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.label_sens_fmt, sensPct.roundToInt()),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Slider(
                        value = sensPct,
                        onValueChange = { sensPct = it },
                        valueRange = 50f..180f,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.label_hud_fmt, hudPct.roundToInt()),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Slider(
                        value = hudPct,
                        onValueChange = { hudPct = it },
                        valueRange = 85f..120f,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.label_audio),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ModalButton(
                            label = stringResource(if (snd) R.string.btn_mute_audio else R.string.btn_unmute_audio),
                            selected = !snd,
                            modifier = Modifier.weight(1f),
                            testTag = "settings_sfx_toggle",
                            onClick = { snd = !snd },
                        )
                        ModalButton(
                            label = stringResource(if (aim) R.string.aim_on else R.string.aim_off),
                            selected = aim,
                            modifier = Modifier.weight(1f),
                            testTag = "settings_aim_toggle",
                            onClick = { aim = !aim },
                        )
                    }
                    Text(
                        text = stringResource(R.string.label_master_vol_fmt, masterPct.roundToInt()),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Slider(
                        value = masterPct,
                        onValueChange = { masterPct = it },
                        valueRange = 0f..100f,
                        enabled = snd,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                        modifier = Modifier.testTag("settings_master_vol"),
                    )
                    Text(
                        text = stringResource(R.string.label_sfx_vol_fmt, sfxPct.roundToInt()),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Slider(
                        value = sfxPct,
                        onValueChange = { sfxPct = it },
                        valueRange = 0f..100f,
                        enabled = snd,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                        modifier = Modifier.testTag("settings_sfx_vol"),
                    )
                    Text(
                        text = stringResource(R.string.label_ambient_vol_fmt, ambientPct.roundToInt()),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Slider(
                        value = ambientPct,
                        onValueChange = { ambientPct = it },
                        valueRange = 0f..100f,
                        enabled = snd,
                        colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                        modifier = Modifier.testTag("settings_ambient_vol"),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = stringResource(R.string.label_graphics),
                        color = Muted,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (q in GraphicsQuality.entries) {
                            ModalButton(
                                label = stringResource(q.labelRes),
                                selected = gfx == q,
                                modifier = Modifier.weight(1f),
                                testTag = "settings_gfx_${q.key}",
                                onClick = { gfx = q },
                            )
                        }
                    }
                }

                ModalButton(
                    label = stringResource(R.string.btn_edit_hud),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_edit_hud",
                    onClick = onEditHud,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModalButton(
                        label = stringResource(R.string.btn_cancel),
                        modifier = Modifier.weight(1f),
                        testTag = "settings_cancel",
                        onClick = onCancel,
                    )
                    ModalButton(
                        label = stringResource(R.string.btn_save),
                        selected = true,
                        modifier = Modifier.weight(1f),
                        testTag = "settings_save",
                        onClick = {
                            onSave(
                                config.copy(
                                    name = name.trim().take(14).ifEmpty { "GHOST_01" },
                                    fpp = fpp,
                                    sens = sensPct / 100f,
                                    hudScale = hudPct / 100f,
                                    snd = snd,
                                    masterVol = masterPct / 100f,
                                    sfxVol = sfxPct / 100f,
                                    ambientVol = ambientPct / 100f,
                                    aimAssist = aim,
                                    graphicsQuality = gfx,
                                )
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun PauseModal(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onLobby: () -> Unit,
) {
    ModalScrim(onDismiss = onResume) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalBorder),
            modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.title_paused),
                    color = Foreground,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp,
                    letterSpacing = 2.sp,
                )
                ModalButton(
                    label = stringResource(R.string.btn_resume),
                    selected = true,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "pause_resume",
                    onClick = onResume,
                )
                ModalButton(
                    label = stringResource(R.string.btn_restart),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "pause_restart",
                    onClick = onRestart,
                )
                ModalButton(
                    label = stringResource(R.string.btn_exit_lobby),
                    textColor = TacticalRed,
                    borderColor = TacticalRed,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "pause_lobby",
                    onClick = onLobby,
                )
            }
        }
    }
}

@Composable
fun ResultModal(
    result: MatchResult,
    onLobby: () -> Unit,
    onPlayAgain: () -> Unit,
) {
    ModalScrim(onDismiss = onLobby) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalBorder),
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(if (result.won) R.string.res_victory else R.string.res_eliminated),
                    color = if (result.won) Amber else TacticalRed,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 30.sp,
                    letterSpacing = 1.6.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = (if (result.isNewBest) "NEW BEST " else "") + "RANK #${result.rank} OF ${result.totalPlayers}",
                    color = Foreground,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 1.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ResultStat(result.kills.toString(), stringResource(R.string.stat_kills), Modifier.weight(1f))
                    ResultStat(result.damage.toString(), stringResource(R.string.stat_dmg), Modifier.weight(1f))
                    ResultStat("${result.timeSec}s", stringResource(R.string.stat_time), Modifier.weight(1f))
                    ResultStat("${result.distanceMeters}m", stringResource(R.string.stat_dist), Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModalButton(
                        label = stringResource(R.string.btn_lobby),
                        modifier = Modifier.weight(1f),
                        testTag = "result_lobby",
                        onClick = onLobby,
                    )
                    ModalButton(
                        label = stringResource(R.string.btn_play_again),
                        selected = true,
                        modifier = Modifier.weight(1f),
                        testTag = "result_play_again",
                        onClick = onPlayAgain,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TacticalSurfaceVariant)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            color = Foreground,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
        )
        Text(
            text = label,
            color = Muted,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
        )
    }
}
