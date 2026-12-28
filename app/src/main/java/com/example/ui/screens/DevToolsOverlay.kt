package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameConst
import com.example.game.GameHudSnapshot
import com.example.game.terrainHeight
import com.example.ui.theme.Amber
import com.example.ui.theme.Cyan
import com.example.ui.theme.Emerald
import com.example.ui.theme.Foreground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.OnAmber
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlassStrong
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.TacticalSurfaceVariant
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevTeleportModal(
    hud: GameHudSnapshot,
    onTeleport: (x: Float, z: Float, alt: Float?, movePlayer: Boolean, flyCamHere: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    val initialX = if (hud.freeCamEnabled) hud.freeCamX else hud.playerX
    val initialZ = if (hud.freeCamEnabled) hud.freeCamZ else hud.playerY

    var selX by remember { mutableFloatStateOf(initialX.coerceIn(0f, GameConst.MAP)) }
    var selZ by remember { mutableFloatStateOf(initialZ.coerceIn(0f, GameConst.MAP)) }
    var xText by remember { mutableStateOf(selX.roundToInt().toString()) }
    var zText by remember { mutableStateOf(selZ.roundToInt().toString()) }
    var altText by remember { mutableStateOf("") }

    fun selectCoordinate(nx: Float, nz: Float) {
        selX = nx.coerceIn(24f, GameConst.MAP - 24f)
        selZ = nz.coerceIn(24f, GameConst.MAP - 24f)
        xText = selX.roundToInt().toString()
        zText = selZ.roundToInt().toString()
    }

    val groundY = terrainHeight(selX, selZ)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD6050A08))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .clickable(enabled = false) {}
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = TacticalSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, TacticalBorder),
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                val wide = maxWidth >= 520.dp
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.dev_tp_title),
                            color = Amber,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            letterSpacing = 1.4.sp,
                        )
                        Surface(
                            color = TacticalSurfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, TacticalBorder),
                        ) {
                            Text(
                                text = "GND ${groundY.roundToInt()}m",
                                color = Cyan,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            DevInteractiveMap(
                                hud = hud,
                                targetX = selX,
                                targetZ = selZ,
                                onPickCoord = ::selectCoordinate,
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(maxHeight = 250.dp),
                            )
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DevCoordControls(
                                    hud = hud,
                                    xText = xText,
                                    zText = zText,
                                    altText = altText,
                                    groundY = groundY,
                                    onXChange = { v ->
                                        xText = v
                                        v.toFloatOrNull()?.let { selX = it.coerceIn(0f, GameConst.MAP) }
                                    },
                                    onZChange = { v ->
                                        zText = v
                                        v.toFloatOrNull()?.let { selZ = it.coerceIn(0f, GameConst.MAP) }
                                    },
                                    onAltChange = { altText = it },
                                    onSnapGround = { altText = "" },
                                    onPickPreset = ::selectCoordinate,
                                    onTeleportPlayer = {
                                        val px = xText.toFloatOrNull() ?: selX
                                        val pz = zText.toFloatOrNull() ?: selZ
                                        val alt = altText.toFloatOrNull()
                                        onTeleport(px, pz, alt, true, false)
                                    },
                                    onFlyCamHere = {
                                        val px = xText.toFloatOrNull() ?: selX
                                        val pz = zText.toFloatOrNull() ?: selZ
                                        val alt = altText.toFloatOrNull()
                                        onTeleport(px, pz, alt, false, true)
                                    },
                                    onClose = onClose,
                                )
                            }
                        }
                    } else {
                        DevInteractiveMap(
                            hud = hud,
                            targetX = selX,
                            targetZ = selZ,
                            onPickCoord = ::selectCoordinate,
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(maxHeight = 240.dp),
                        )
                        DevCoordControls(
                            hud = hud,
                            xText = xText,
                            zText = zText,
                            altText = altText,
                            groundY = groundY,
                            onXChange = { v ->
                                xText = v
                                v.toFloatOrNull()?.let { selX = it.coerceIn(0f, GameConst.MAP) }
                            },
                            onZChange = { v ->
                                zText = v
                                v.toFloatOrNull()?.let { selZ = it.coerceIn(0f, GameConst.MAP) }
                            },
                            onAltChange = { altText = it },
                            onSnapGround = { altText = "" },
                            onPickPreset = ::selectCoordinate,
                            onTeleportPlayer = {
                                val px = xText.toFloatOrNull() ?: selX
                                val pz = zText.toFloatOrNull() ?: selZ
                                val alt = altText.toFloatOrNull()
                                onTeleport(px, pz, alt, true, false)
                            },
                            onFlyCamHere = {
                                val px = xText.toFloatOrNull() ?: selX
                                val pz = zText.toFloatOrNull() ?: selZ
                                val alt = altText.toFloatOrNull()
                                onTeleport(px, pz, alt, false, true)
                            },
                            onClose = onClose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DevInteractiveMap(
    hud: GameHudSnapshot,
    targetX: Float,
    targetZ: Float,
    onPickCoord: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF213C24))
            .border(1.5.dp, TacticalBorder, RoundedCornerShape(12.dp))
            .testTag("dev_tp_map_canvas")
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val wx = (offset.x / size.width.coerceAtLeast(1)) * GameConst.MAP
                    val wz = (offset.y / size.height.coerceAtLeast(1)) * GameConst.MAP
                    onPickCoord(wx, wz)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val wx = (change.position.x / size.width.coerceAtLeast(1)) * GameConst.MAP
                    val wz = (change.position.y / size.height.coerceAtLeast(1)) * GameConst.MAP
                    onPickCoord(wx, wz)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.width
            val sc = side / GameConst.MAP

            // Coordinate grid every 2000 units
            for (g in 2000..10000 step 2000) {
                val p = g * sc
                drawLine(Color.White.copy(alpha = 0.08f), Offset(p, 0f), Offset(p, side), strokeWidth = 1f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, p), Offset(side, p), strokeWidth = 1f)
            }

            // Towns
            for (town in GameConst.TOWNS) {
                val tx = (town.centerX - town.halfW) * sc
                val ty = (town.centerY - town.halfH) * sc
                val tw = town.halfW * 2f * sc
                val th = town.halfH * 2f * sc
                drawRect(
                    color = if (town.major) Color(0x38E5B869) else Color(0x28D4B07A),
                    topLeft = Offset(tx, ty),
                    size = Size(tw, th),
                )
                drawRect(
                    color = if (town.major) Amber.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.45f),
                    topLeft = Offset(tx, ty),
                    size = Size(tw, th),
                    style = Stroke(width = 1.2f * density),
                )
            }

            // Roads
            val roadY = GameConst.ROAD_EW_Y * sc
            val gorX = GameConst.ROAD_GORARI_X * sc
            val bikX = GameConst.ROAD_BIKRAMGANJ_X * sc
            drawLine(Color(0xFF474E56), Offset(0f, roadY), Offset(side, roadY), strokeWidth = 3.5f * density)
            drawLine(Color(0xFF474E56), Offset(bikX, 0f), Offset(bikX, side), strokeWidth = 3.5f * density)
            drawLine(Color(0xFF474E56), Offset(gorX, 0f), Offset(gorX, side), strokeWidth = 2.6f * density)

            // Houses, vehicles, drops
            for (h in hud.minimapHouses) {
                drawRect(
                    color = Color(0xFFC2986A),
                    topLeft = Offset(h.x * sc, h.y * sc),
                    size = Size(maxOf(2f, h.w * sc), maxOf(2f, h.h * sc)),
                )
            }
            for (v in hud.minimapVehicles) {
                drawRect(
                    color = Amber,
                    topLeft = Offset(v.x * sc - 2f, v.y * sc - 2f),
                    size = Size(4f, 4f),
                )
            }
            for (d in hud.minimapDrops) {
                drawRect(
                    color = TacticalRed,
                    topLeft = Offset(d.x * sc - 4f, d.y * sc - 4f),
                    size = Size(8f, 8f),
                )
            }

            // Zones
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = hud.nextZoneR * sc,
                center = Offset(hud.nextZoneX * sc, hud.nextZoneY * sc),
                style = Stroke(width = 1.2f * density, pathEffect = dash),
            )
            drawCircle(
                color = Cyan,
                radius = hud.zoneR * sc,
                center = Offset(hud.zoneX * sc, hud.zoneY * sc),
                style = Stroke(width = 1.8f * density),
            )

            // Town names
            val nc = drawContext.canvas.nativeCanvas
            labelPaint.textSize = 9.5f * density
            for (town in GameConst.TOWNS) {
                labelPaint.color = if (town.major) android.graphics.Color.rgb(255, 224, 130) else android.graphics.Color.WHITE
                val lx = (town.centerX * sc).coerceIn(28f * density, side - 28f * density)
                val ly = ((town.centerY - town.halfH - 220f) * sc).coerceIn(12f * density, side - 6f * density)
                nc.drawText(town.name, lx, ly, labelPaint)
            }

            // Player & Free-cam dots
            drawCircle(Color.White, radius = 4f * density, center = Offset(hud.playerX * sc, hud.playerY * sc))
            drawCircle(Cyan, radius = 2.5f * density, center = Offset(hud.playerX * sc, hud.playerY * sc))
            if (hud.freeCamEnabled) {
                drawCircle(Color.White, radius = 3.8f * density, center = Offset(hud.freeCamX * sc, hud.freeCamZ * sc))
                drawCircle(Emerald, radius = 2.3f * density, center = Offset(hud.freeCamX * sc, hud.freeCamZ * sc))
            }

            // Target crosshair
            val tx = targetX * sc
            val ty = targetZ * sc
            drawLine(Amber.copy(alpha = 0.55f), Offset(tx, 0f), Offset(tx, side), strokeWidth = 1f * density)
            drawLine(Amber.copy(alpha = 0.55f), Offset(0f, ty), Offset(side, ty), strokeWidth = 1f * density)
            drawCircle(Amber, radius = 8f * density, center = Offset(tx, ty), style = Stroke(width = 2.2f * density))
            drawCircle(Color.White, radius = 2.5f * density, center = Offset(tx, ty))
        }

        Surface(
            color = TacticalGlassStrong,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(6.dp),
        ) {
            Text(
                text = "X:${targetX.roundToInt()}  Z:${targetZ.roundToInt()}",
                color = Amber,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevCoordControls(
    hud: GameHudSnapshot,
    xText: String,
    zText: String,
    altText: String,
    groundY: Float,
    onXChange: (String) -> Unit,
    onZChange: (String) -> Unit,
    onAltChange: (String) -> Unit,
    onSnapGround: () -> Unit,
    onPickPreset: (Float, Float) -> Unit,
    onTeleportPlayer: () -> Unit,
    onFlyCamHere: () -> Unit,
    onClose: () -> Unit,
) {
    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Amber,
        unfocusedBorderColor = TacticalBorder,
        focusedTextColor = Foreground,
        unfocusedTextColor = Foreground,
        cursorColor = Amber,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = xText,
            onValueChange = { s -> if (s.length <= 5 && s.all { it.isDigit() || it == '.' }) onXChange(s) },
            singleLine = true,
            label = { Text(stringResource(R.string.dev_coord_x), fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = tfColors,
            modifier = Modifier
                .weight(1f)
                .testTag("dev_tp_x_input"),
        )
        OutlinedTextField(
            value = zText,
            onValueChange = { s -> if (s.length <= 5 && s.all { it.isDigit() || it == '.' }) onZChange(s) },
            singleLine = true,
            label = { Text(stringResource(R.string.dev_coord_z), fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = tfColors,
            modifier = Modifier
                .weight(1f)
                .testTag("dev_tp_z_input"),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = altText,
            onValueChange = { s -> if (s.length <= 5 && s.all { it.isDigit() || it == '.' }) onAltChange(s) },
            singleLine = true,
            placeholder = { Text("${groundY.roundToInt()}m", fontSize = 12.sp, color = Muted) },
            label = { Text(stringResource(R.string.dev_coord_alt), fontSize = 11.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = tfColors,
            modifier = Modifier
                .weight(1f)
                .testTag("dev_tp_alt_input"),
        )
        DevActionChip(
            label = stringResource(R.string.dev_ground_snap),
            bgColor = TacticalSurfaceVariant,
            textColor = Cyan,
            borderColor = Cyan.copy(alpha = 0.6f),
            testTag = "dev_tp_snap_ground",
            onClick = onSnapGround,
        )
    }

    Text(
        text = stringResource(R.string.dev_presets),
        color = Muted,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.8.sp,
    )

    val gorari = GameConst.TOWN_GORARI
    val bikram = GameConst.TOWN_BIKRAMGANJ
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DevPresetPill(stringResource(R.string.dev_preset_gorari)) { onPickPreset(gorari.centerX, gorari.centerY) }
        DevPresetPill(stringResource(R.string.dev_preset_bikramganj)) { onPickPreset(bikram.centerX, bikram.centerY) }
        DevPresetPill(stringResource(R.string.dev_preset_highway)) { onPickPreset(5200f, GameConst.ROAD_EW_Y) }
        DevPresetPill(stringResource(R.string.dev_preset_center)) { onPickPreset(GameConst.HALF_MAP, GameConst.HALF_MAP) }
        DevPresetPill(stringResource(R.string.dev_preset_zone)) { onPickPreset(hud.zoneX, hud.zoneY) }
        hud.minimapDrops.firstOrNull()?.let { drop ->
            DevPresetPill(stringResource(R.string.dev_preset_drop)) { onPickPreset(drop.x, drop.y) }
        }
    }

    Spacer(Modifier.height(2.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DevActionChip(
            label = stringResource(R.string.dev_tp_player),
            bgColor = Amber,
            textColor = OnAmber,
            borderColor = Color.White,
            modifier = Modifier.weight(1f),
            testTag = "dev_tp_player",
            onClick = onTeleportPlayer,
        )
        DevActionChip(
            label = stringResource(R.string.dev_tp_cam),
            bgColor = Cyan,
            textColor = OnAmber,
            borderColor = Color.White,
            modifier = Modifier.weight(1f),
            testTag = "dev_tp_cam",
            onClick = onFlyCamHere,
        )
    }
    DevActionChip(
        label = stringResource(R.string.btn_close),
        bgColor = Color(0xC20A1310),
        textColor = Foreground,
        borderColor = TacticalBorder,
        modifier = Modifier.fillMaxWidth(),
        testTag = "dev_tp_close",
        onClick = onClose,
    )
}

@Composable
private fun DevPresetPill(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        color = TacticalSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, TacticalBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = Foreground,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun DevActionChip(
    label: String,
    bgColor: Color,
    textColor: Color,
    borderColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = textColor,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                letterSpacing = 0.6.sp,
            )
        }
    }
}
