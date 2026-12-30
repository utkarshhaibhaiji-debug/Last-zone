package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameConfig
import com.example.game.HudLayout
import com.example.ui.components.ActionIcons
import com.example.ui.theme.Amber
import com.example.ui.theme.Cyan
import com.example.ui.theme.Foreground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.OnAmber
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlassStrong
import com.example.ui.theme.TacticalRedLight
import kotlin.math.roundToInt

private enum class HudGroup { COMBAT, FIRE, UTILITY, WEAPONS }

@Composable
fun HudEditorOverlay(
    config: GameConfig,
    onCancel: () -> Unit,
    onSave: (HudLayout, Float) -> Unit,
) {
    BackHandler(onBack = onCancel)

    var layout by remember(config) { mutableStateOf(config.hudLayout.clamped()) }
    var hudScale by remember(config) { mutableFloatStateOf(config.hudScale.coerceIn(0.85f, 1.2f)) }
    var selected by remember { mutableStateOf(HudGroup.COMBAT) }
    val density = LocalDensity.current.density

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6070B12)),
    ) {
        // Subtle alignment grid so players can place controls symmetrically
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 48.dp.toPx()
            val gridColor = Color.White.copy(alpha = 0.08f)
            var x = step
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
            drawLine(
                Amber.copy(alpha = 0.18f),
                Offset(size.width * 0.5f, 0f),
                Offset(size.width * 0.5f, size.height),
                strokeWidth = 1.5f,
            )
        }

        // Safe-area draggable HUD ghosts matching live HudOverlay positions
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            // Top floating toolbar
            Surface(
                color = TacticalGlassStrong,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.2.dp, TacticalBorder),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.hud_editor_title),
                                color = Amber,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                letterSpacing = 1.4.sp,
                            )
                            Text(
                                text = stringResource(R.string.hud_editor_hint),
                                color = Muted,
                                fontFamily = InterFontFamily,
                                fontSize = 11.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    layout = HudLayout()
                                    hudScale = 1.0f
                                },
                                border = BorderStroke(1.dp, TacticalBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hud_editor_reset"),
                            ) {
                                Text(
                                    text = stringResource(R.string.hud_editor_reset),
                                    color = Foreground,
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                            OutlinedButton(
                                onClick = onCancel,
                                border = BorderStroke(1.dp, TacticalBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hud_editor_cancel"),
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_cancel),
                                    color = Muted,
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                            Button(
                                onClick = { onSave(layout.clamped(), hudScale.coerceIn(0.85f, 1.2f)) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Amber,
                                    contentColor = OnAmber,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hud_editor_save"),
                            ) {
                                Text(
                                    text = stringResource(R.string.btn_save),
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_hud_fmt, (hudScale * 100f).roundToInt()),
                                color = Muted,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                            Slider(
                                value = hudScale,
                                onValueChange = { hudScale = it },
                                valueRange = 0.85f..1.2f,
                                colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber),
                                modifier = Modifier.testTag("hud_editor_scale_slider"),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.label_fire_size_fmt, (layout.fireScale * 100f).roundToInt()),
                                color = Muted,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                            )
                            Slider(
                                value = layout.fireScale,
                                onValueChange = { layout = layout.copy(fireScale = it).clamped() },
                                valueRange = 0.8f..1.35f,
                                colors = SliderDefaults.colors(thumbColor = TacticalRedLight, activeTrackColor = TacticalRedLight),
                                modifier = Modifier.testTag("hud_editor_fire_slider"),
                            )
                        }
                    }
                }
            }

            // Draggable Utility Row (Bottom-Left)
            val utilityLabel = stringResource(R.string.hud_grp_utility)
            val utilityCd = stringResource(R.string.cd_hud_editor_drag, utilityLabel)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 8.dp)
                    .offset(x = layout.utilityX.dp, y = layout.utilityY.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x66111827))
                    .border(
                        width = if (selected == HudGroup.UTILITY) 2.dp else 1.2.dp,
                        color = if (selected == HudGroup.UTILITY) Amber else Cyan.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .semantics { contentDescription = utilityCd }
                    .testTag("hud_drag_utility")
                    .pointerInput(density) {
                        detectDragGestures(
                            onDragStart = { selected = HudGroup.UTILITY },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                layout = layout.copy(
                                    utilityX = layout.utilityX + dragAmount.x / density,
                                    utilityY = layout.utilityY + dragAmount.y / density,
                                ).clamped()
                            },
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = utilityLabel,
                        color = if (selected == HudGroup.UTILITY) Amber else Color.White,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GhostCircle(icon = ActionIcons.Bag, label = stringResource(R.string.hud_bag), size = 44.dp)
                        GhostCircle(icon = ActionIcons.Med, label = stringResource(R.string.hud_med), size = 44.dp)
                        GhostCircle(icon = ActionIcons.Frag, label = stringResource(R.string.hud_frag), size = 44.dp)
                    }
                }
            }

            // Draggable Weapons & HP Bar (Bottom-Center)
            val weaponsLabel = stringResource(R.string.hud_grp_weapons)
            val weaponsCd = stringResource(R.string.cd_hud_editor_drag, weaponsLabel)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(x = layout.weaponsX.dp, y = layout.weaponsY.dp)
                    .width(216.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x66111827))
                    .border(
                        width = if (selected == HudGroup.WEAPONS) 2.dp else 1.2.dp,
                        color = if (selected == HudGroup.WEAPONS) Amber else Cyan.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .semantics { contentDescription = weaponsCd }
                    .testTag("hud_drag_weapons")
                    .pointerInput(density) {
                        detectDragGestures(
                            onDragStart = { selected = HudGroup.WEAPONS },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                layout = layout.copy(
                                    weaponsX = layout.weaponsX + dragAmount.x / density,
                                    weaponsY = layout.weaponsY + dragAmount.y / density,
                                ).clamped()
                            },
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = weaponsLabel,
                        color = if (selected == HudGroup.WEAPONS) Amber else Color.White,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        textAlign = TextAlign.Center,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GhostAmmoChip(name = "AK-M", count = "30 / 165", active = true)
                        GhostAmmoChip(name = "MP5", count = "30 / 165", active = false)
                    }
                }
            }

            // Draggable Combat Cluster + Independently Draggable Fire Button (Bottom-Right)
            val combatLabel = stringResource(R.string.hud_grp_combat)
            val combatCd = stringResource(R.string.cd_hud_editor_drag, combatLabel)
            val fireLabel = stringResource(R.string.hud_grp_fire)
            val fireCd = stringResource(R.string.cd_hud_editor_drag, fireLabel)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = layout.combatX.dp, y = layout.combatY.dp)
                    .graphicsLayer {
                        scaleX = hudScale
                        scaleY = hudScale
                        transformOrigin = TransformOrigin(1f, 1f)
                    }
                    .size(width = 214.dp, height = 200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x55111827))
                    .border(
                        width = if (selected == HudGroup.COMBAT) 2.dp else 1.2.dp,
                        color = if (selected == HudGroup.COMBAT) Amber else Cyan.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .semantics { contentDescription = combatCd }
                    .testTag("hud_drag_combat")
                    .pointerInput(density) {
                        detectDragGestures(
                            onDragStart = { selected = HudGroup.COMBAT },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                layout = layout.copy(
                                    combatX = layout.combatX + dragAmount.x / density,
                                    combatY = layout.combatY + dragAmount.y / density,
                                ).clamped()
                            },
                        )
                    },
            ) {
                Text(
                    text = combatLabel,
                    color = if (selected == HudGroup.COMBAT) Amber else Color.White.copy(alpha = 0.8f),
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp),
                )
                GhostCircle(
                    icon = ActionIcons.Jump,
                    label = stringResource(R.string.hud_jump),
                    size = 44.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp, top = 16.dp),
                )
                GhostCircle(
                    icon = ActionIcons.Reload,
                    label = null,
                    size = 44.dp,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 76.dp, top = 22.dp),
                )
                GhostCircle(
                    icon = ActionIcons.Scope,
                    label = stringResource(R.string.hud_scope),
                    size = 46.dp,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 74.dp),
                )
                GhostCircle(
                    icon = ActionIcons.Crouch,
                    label = stringResource(R.string.hud_crouch),
                    size = 44.dp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 8.dp),
                )

                // Independent draggable FIRE button
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 4.dp)
                        .offset(x = layout.fireX.dp, y = layout.fireY.dp)
                        .graphicsLayer {
                            scaleX = layout.fireScale
                            scaleY = layout.fireScale
                        }
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(TacticalRedLight.copy(alpha = 0.65f))
                        .border(
                            width = if (selected == HudGroup.FIRE) 3.dp else 2.dp,
                            color = if (selected == HudGroup.FIRE) Amber else Color.White,
                            shape = CircleShape,
                        )
                        .semantics { contentDescription = fireCd }
                        .testTag("hud_drag_fire")
                        .pointerInput(density, hudScale) {
                            detectDragGestures(
                                onDragStart = { selected = HudGroup.FIRE },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val s = hudScale.coerceAtLeast(0.5f)
                                    layout = layout.copy(
                                        fireX = layout.fireX + dragAmount.x / (density * s),
                                        fireY = layout.fireY + dragAmount.y / (density * s),
                                    ).clamped()
                                },
                            )
                        },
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
    }
}

@Composable
private fun GhostAmmoChip(
    name: String,
    count: String,
    active: Boolean,
) {
    Surface(
        color = if (active) Amber.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(if (active) 1.8.dp else 1.dp, if (active) Amber else Color.White.copy(alpha = 0.42f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = ActionIcons.Bullet,
                    contentDescription = null,
                    tint = if (active) Amber else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = count,
                    color = Color.White.copy(alpha = 0.92f),
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    lineHeight = 11.sp,
                )
            }
            Text(
                text = name,
                color = if (active) Amber else Color.White.copy(alpha = 0.72f),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 7.5.sp,
                lineHeight = 8.5.sp,
            )
        }
    }
}

@Composable
private fun GhostCircle(
    icon: ImageVector,
    label: String?,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (label.isNullOrEmpty()) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.95f),
                modifier = Modifier.size(26.dp),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.9f),
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    lineHeight = 8.5.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
