package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameConst
import com.example.game.GameHudSnapshot
import com.example.game.HitMarkerKind
import com.example.ui.theme.Amber
import com.example.ui.theme.Cyan
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.Foreground
import com.example.ui.theme.Gold
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlass
import com.example.ui.theme.TacticalRed
import com.example.ui.theme.TacticalRedLight
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VignetteAndDangerOverlay(dangerAlpha: Float) {
    if (dangerAlpha <= 0.01f) return
    val dangerBrush = remember {
        Brush.radialGradient(
            0.45f to Color.Transparent,
            1.0f to TacticalRed.copy(alpha = 0.62f),
        )
    }
    val clamped = dangerAlpha.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = clamped }
            .background(dangerBrush)
    )
}

@Composable
fun ScopeOverlay(visible: Boolean, label: String) {
    if (!visible) return
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.48f
            val r = minOf(size.width, size.height) * 0.36f
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.25f to Color.Transparent,
                        0.27f to Color(0xEB000000),
                        0.65f to Color(0xFA000000),
                    ),
                    center = Offset(cx, cy),
                    radius = maxOf(size.width, size.height) * 0.65f,
                )
            )
            // Hairlines
            drawLine(Color(0xD9000000), Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 2.5f)
            drawLine(Color(0xD9000000), Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 2.5f)
            // Subtle ticks
            for (i in -3..3) {
                if (i == 0) continue
                val dx = i * r * 0.14f
                drawLine(Color(0x99000000), Offset(cx + dx, cy - 8f), Offset(cx + dx, cy + 8f), strokeWidth = 1.8f)
                drawLine(Color(0x99000000), Offset(cx - 8f, cy + dx), Offset(cx + 8f, cy + dx), strokeWidth = 1.8f)
            }
            // Red dot
            drawCircle(TacticalRed.copy(alpha = 0.45f), radius = 10f, center = Offset(cx, cy))
            drawCircle(TacticalRed, radius = 4.5f, center = Offset(cx, cy))
        }
        Text(
            text = label,
            color = Amber,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = 2.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp),
        )
    }
}

@Composable
fun CrosshairOverlay(spread: Float, visible: Boolean) {
    if (!visible) return
    Canvas(modifier = Modifier.fillMaxSize().testTag("hud_crosshair")) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.50f
        val gap = (8f + spread * 14f) * density
        val len = 11f * density
        val thickness = 2.5f * density
        val shadowColor = Color(0x99000000)
        val lineColor = Color(0xEBFFFFFF)

        // Left, Right, Top, Bottom ticks with subtle shadow outline
        fun hTick(x0: Float, x1: Float) {
            drawLine(shadowColor, Offset(x0, cy), Offset(x1, cy), strokeWidth = thickness + 2f, cap = StrokeCap.Round)
            drawLine(lineColor, Offset(x0, cy), Offset(x1, cy), strokeWidth = thickness, cap = StrokeCap.Round)
        }
        fun vTick(y0: Float, y1: Float) {
            drawLine(shadowColor, Offset(cx, y0), Offset(cx, y1), strokeWidth = thickness + 2f, cap = StrokeCap.Round)
            drawLine(lineColor, Offset(cx, y0), Offset(cx, y1), strokeWidth = thickness, cap = StrokeCap.Round)
        }
        hTick(cx - gap - len, cx - gap)
        hTick(cx + gap, cx + gap + len)
        vTick(cy - gap - len, cy - gap)
        vTick(cy + gap, cy + gap + len)
        drawCircle(Amber, radius = 2.2f * density, center = Offset(cx, cy))
    }
}

@Composable
fun HitMarkerOverlay(kind: HitMarkerKind, alpha: Float) {
    if (alpha <= 0.01f || kind == HitMarkerKind.NONE) return
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha)
            .testTag("hud_hit_marker")
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.50f
        val shadow = Color(0x88000000)
        when (kind) {
            HitMarkerKind.HEADSHOT -> {
                // Distinct gold/amber double chevron X + diamond ring for headshots
                val inner = 6.5f * density
                val outer = 20f * density
                val sw = 3.6f * density
                val ringR = 14f * density
                // Outer diamond frame
                drawLine(shadow, Offset(cx, cy - ringR), Offset(cx + ringR, cy), strokeWidth = 3.8f * density, cap = StrokeCap.Round)
                drawLine(shadow, Offset(cx + ringR, cy), Offset(cx, cy + ringR), strokeWidth = 3.8f * density, cap = StrokeCap.Round)
                drawLine(shadow, Offset(cx, cy + ringR), Offset(cx - ringR, cy), strokeWidth = 3.8f * density, cap = StrokeCap.Round)
                drawLine(shadow, Offset(cx - ringR, cy), Offset(cx, cy - ringR), strokeWidth = 3.8f * density, cap = StrokeCap.Round)
                drawLine(Gold, Offset(cx, cy - ringR), Offset(cx + ringR, cy), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                drawLine(Gold, Offset(cx + ringR, cy), Offset(cx, cy + ringR), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                drawLine(Gold, Offset(cx, cy + ringR), Offset(cx - ringR, cy), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                drawLine(Gold, Offset(cx - ringR, cy), Offset(cx, cy - ringR), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                // Bold diagonal X with crisp white-gold core
                rotate(45f, pivot = Offset(cx, cy)) {
                    drawLine(shadow, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = sw + 2f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeWidth = sw + 2f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = sw + 2f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeWidth = sw + 2f * density, cap = StrokeCap.Round)
                    drawLine(Gold, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Gold, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Gold, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Gold, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
            HitMarkerKind.KILL -> {
                val inner = 6.5f * density
                val outer = 23f * density
                val sw = 4.2f * density
                rotate(45f, pivot = Offset(cx, cy)) {
                    drawLine(TacticalRed, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(TacticalRed, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(TacticalRed, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(TacticalRed, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx, cy - outer * 0.72f), Offset(cx, cy - inner), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx, cy + inner), Offset(cx, cy + outer * 0.72f), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx - outer * 0.72f, cy), Offset(cx - inner, cy), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx + inner, cy), Offset(cx + outer * 0.72f, cy), strokeWidth = 2.0f * density, cap = StrokeCap.Round)
                }
            }
            else -> {
                // Crisp white diagonal X for normal body hits
                val inner = 6f * density
                val outer = 16.5f * density
                val sw = 2.8f * density
                rotate(45f, pivot = Offset(cx, cy)) {
                    drawLine(shadow, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = sw + 1.8f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeWidth = sw + 1.8f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = sw + 1.8f * density, cap = StrokeCap.Round)
                    drawLine(shadow, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeWidth = sw + 1.8f * density, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx, cy - outer), Offset(cx, cy - inner), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx, cy + inner), Offset(cx, cy + outer), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx - outer, cy), Offset(cx - inner, cy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(cx + inner, cy), Offset(cx + outer, cy), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
fun HurtArcOverlay(alpha: Float, angleDeg: Float) {
    if (alpha <= 0.01f) return
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha)
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.50f
        val rad = 68f * density
        rotate(angleDeg, pivot = Offset(cx, cy)) {
            drawArc(
                color = TacticalRed.copy(alpha = 0.92f),
                startAngle = -125f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(cx - rad, cy - rad),
                size = Size(rad * 2f, rad * 2f),
                style = Stroke(width = 5f * density, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
fun DamageNumbersLayer(hud: GameHudSnapshot) {
    if (hud.damageNumbers.isEmpty()) return
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        hud.damageNumbers.forEach { dn ->
            val color = when {
                dn.isHeadshot -> Gold
                dn.isArmor -> Cyan
                else -> Color.White
            }
            Text(
                text = dn.text,
                color = color,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (dn.isHeadshot) 16.sp else 14.sp,
                modifier = Modifier
                    .alpha(dn.alpha)
                    .offset {
                        IntOffset(
                            (dn.xFrac * wPx - 20f).roundToInt(),
                            (dn.yFrac * hPx - 16f).roundToInt(),
                        )
                    },
            )
        }
    }
}

@Composable
fun PickupLabelsLayer(hud: GameHudSnapshot) {
    if (hud.pickupLabels.isEmpty()) return
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pickup_labels_layer"),
    ) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        hud.pickupLabels.forEachIndexed { idx, lbl ->
            val accent = if (lbl.isAmmo) Amber else Cyan
            Surface(
                color = Color(0xCC0A120F),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.78f)),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (lbl.xFrac * wPx - 34f * density.density).roundToInt(),
                            (lbl.yFrac * hPx - 28f * density.density).roundToInt(),
                        )
                    }
                    .testTag("pickup_label_$idx"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = lbl.title,
                        color = accent,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = lbl.countText,
                        color = Color.White,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun VirtualJoystickOverlay(hud: GameHudSnapshot) {
    if (!hud.joystickActive) return
    val density = LocalDensity.current
    val ringSizePx = with(density) { 108.dp.toPx() }
    val knobSizePx = with(density) { 38.dp.toPx() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (hud.joystickOriginX - ringSizePx * 0.5f).roundToInt(),
                        (hud.joystickOriginY - ringSizePx * 0.5f).roundToInt(),
                    )
                }
                .size(108.dp)
                .clip(CircleShape)
                .background(Amber.copy(alpha = 0.14f))
                .border(2.dp, Amber.copy(alpha = 0.82f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            hud.joystickKnobX.roundToInt(),
                            hud.joystickKnobY.roundToInt(),
                        )
                    }
                    .size(with(density) { knobSizePx.toDp() })
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
            )
        }
    }
}

@Composable
fun CompassBar(headingDeg: Float, safeZoneBearingDeg: Float, modifier: Modifier = Modifier) {
    val textPaint = androidx.compose.runtime.remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val diamondPath = remember { Path() }
    Box(
        modifier = modifier
            .width(196.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(TacticalGlass)
            .border(1.dp, TacticalBorder, RoundedCornerShape(10.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cw = size.width
            val ch = size.height
            var d = 0
            while (d < 360) {
                var df = d - headingDeg
                while (df > 180f) df -= 360f
                while (df < -180f) df += 360f
                if (abs(df) <= 70f) {
                    val x = cw * 0.5f + df * (cw / 140f)
                    val major = d % 45 == 0
                    drawLine(
                        color = if (major) Color.White else Color.White.copy(alpha = 0.38f),
                        start = Offset(x, ch - if (major) 10f * density else 6f * density),
                        end = Offset(x, ch),
                        strokeWidth = if (major) 2f * density else 1f * density,
                    )
                }
                d += 15
            }
            var sf = safeZoneBearingDeg - headingDeg
            while (sf > 180f) sf -= 360f
            while (sf < -180f) sf += 360f
            val sx = (cw * 0.5f + sf * (cw / 140f)).coerceIn(8f * density, cw - 8f * density)
            diamondPath.reset()
            diamondPath.moveTo(sx, 2f * density)
            diamondPath.lineTo(sx + 5.5f * density, 7.5f * density)
            diamondPath.lineTo(sx, 13f * density)
            diamondPath.lineTo(sx - 5.5f * density, 7.5f * density)
            diamondPath.close()
            drawPath(diamondPath, Cyan)
            textPaint.textSize = 10f * density
            drawContext.canvas.nativeCanvas.drawText(
                "${headingDeg.roundToInt()}°",
                cw * 0.5f,
                13.5f * density,
                textPaint,
            )
        }
    }
}

@Composable
fun MinimapCard(hud: GameHudSnapshot, modifier: Modifier = Modifier) {
    val borderColor = if (hud.outOfZone) TacticalRed else Color.White.copy(alpha = 0.78f)
    val labelFill = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            color = android.graphics.Color.WHITE
        }
    }
    val labelStroke = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            style = android.graphics.Paint.Style.STROKE
            color = android.graphics.Color.argb(225, 10, 18, 12)
        }
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f) }
    val conePath = remember { Path() }
    val planePath = remember { Path() }
    Box(
        modifier = modifier
            .size(118.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF28462A))
            .border(2.dp, borderColor, RoundedCornerShape(12.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = size.width
            val sc = side / GameConst.MAP
            val roadY = GameConst.ROAD_EW_Y * sc
            val gorX = GameConst.ROAD_GORARI_X * sc
            val bikX = GameConst.ROAD_BIKRAMGANJ_X * sc

            // Town district shading (Bikramganj visibly larger than Gorari)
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
                    color = if (town.major) Color(0x99F2C14E) else Color(0x70FFFFFF),
                    topLeft = Offset(tx, ty),
                    size = Size(tw, th),
                    style = Stroke(width = if (town.major) 1.3f * density else 1f * density),
                )
            }

            // Highway connecting Gorari <-> Bikramganj + both N-S town roads
            drawLine(Color(0xFF474E56), Offset(0f, roadY), Offset(side, roadY), strokeWidth = 3.6f * density)
            drawLine(Color(0xFF474E56), Offset(bikX, 0f), Offset(bikX, side), strokeWidth = 3.6f * density)
            drawLine(Color(0xFF474E56), Offset(gorX, 0f), Offset(gorX, side), strokeWidth = 2.6f * density)

            // Compounds
            for (h in hud.minimapHouses) {
                drawRect(
                    color = Color(0xFFC2986A),
                    topLeft = Offset(h.x * sc, h.y * sc),
                    size = Size(maxOf(2f, h.w * sc), maxOf(2f, h.h * sc)),
                )
            }
            // Vehicles
            for (v in hud.minimapVehicles) {
                drawRect(
                    color = Amber,
                    topLeft = Offset(v.x * sc - 1.5f, v.y * sc - 1.5f),
                    size = Size(3f, 3f),
                )
            }
            // Supply drops
            for (d in hud.minimapDrops) {
                drawRect(
                    color = TacticalRed,
                    topLeft = Offset(d.x * sc - 3.5f, d.y * sc - 3.5f),
                    size = Size(7f, 7f),
                )
            }
            // Next safe zone (dashed white) + line from player
            drawCircle(
                color = Color.White,
                radius = hud.nextZoneR * sc,
                center = Offset(hud.nextZoneX * sc, hud.nextZoneY * sc),
                style = Stroke(width = 1.4f * density, pathEffect = dashEffect),
            )
            drawLine(
                color = Color.White.copy(alpha = 0.78f),
                start = Offset(hud.playerX * sc, hud.playerY * sc),
                end = Offset(hud.nextZoneX * sc, hud.nextZoneY * sc),
                strokeWidth = 1.2f * density,
                pathEffect = dashEffect,
            )
            // Current electric zone (cyan)
            drawCircle(
                color = Cyan,
                radius = hud.zoneR * sc,
                center = Offset(hud.zoneX * sc, hud.zoneY * sc),
                style = Stroke(width = 2f * density),
            )
            // Straight 8-way airplane flight path & live aircraft marker
            if (hud.planeActive) {
                val pColor = if (hud.planeIsDrop) Amber else Color(0xFFFFB74D)
                drawLine(
                    color = pColor.copy(alpha = 0.85f),
                    start = Offset(hud.planeStartX * sc, hud.planeStartY * sc),
                    end = Offset(hud.planeEndX * sc, hud.planeEndY * sc),
                    strokeWidth = (if (hud.planeIsDrop) 1.8f else 1.2f) * density,
                    pathEffect = dashEffect,
                )
                val px = hud.planeX * sc
                val py = hud.planeY * sc
                val ca = cos(hud.planeAng)
                val sa = sin(hud.planeAng)
                val nx = -sa
                val ny = ca
                val sz = 5.2f * density
                planePath.reset()
                planePath.moveTo(px + ca * sz * 1.15f, py + sa * sz * 1.15f)
                planePath.lineTo(px - ca * sz * 0.65f + nx * sz * 0.95f, py - sa * sz * 0.65f + ny * sz * 0.95f)
                planePath.lineTo(px - ca * sz * 0.30f, py - sa * sz * 0.30f)
                planePath.lineTo(px - ca * sz * 0.65f - nx * sz * 0.95f, py - sa * sz * 0.65f - ny * sz * 0.95f)
                planePath.close()
                drawPath(planePath, pColor)
                drawPath(planePath, Color.White, style = Stroke(width = 0.8f * density))
            }
            // Enemies (nearby or firing)
            for (e in hud.minimapEnemies) {
                drawCircle(
                    color = if (e.firing) TacticalRed else Color(0xFFFF9800),
                    radius = if (e.firing) 3.5f * density else 2.2f * density,
                    center = Offset(e.x * sc, e.y * sc),
                )
            }
            // Town name labels (Bikramganj bold & larger)
            val nc = drawContext.canvas.nativeCanvas
            for (town in GameConst.TOWNS) {
                val ts = (if (town.major) 8.4f else 6.8f) * density
                labelStroke.textSize = ts
                labelStroke.strokeWidth = (if (town.major) 2.6f else 2.0f) * density
                labelFill.textSize = ts
                labelFill.color = if (town.major) android.graphics.Color.rgb(255, 224, 130) else android.graphics.Color.WHITE
                val lx = town.centerX * sc
                val ly = if (town.major) (town.centerY - town.halfH - 280f) * sc else (town.centerY + town.halfH + 920f) * sc
                val clampedLy = ly.coerceIn(ts + 2f * density, side - 3f * density)
                val clampedLx = lx.coerceIn(22f * density, side - 28f * density)
                nc.drawText(town.name, clampedLx, clampedLy, labelStroke)
                nc.drawText(town.name, clampedLx, clampedLy, labelFill)
            }
            // Active viewer FOV cone (Free-Cam or Player)
            val viewX = if (hud.freeCamEnabled) hud.freeCamX else hud.playerX
            val viewY = if (hud.freeCamEnabled) hud.freeCamZ else hud.playerY
            val viewAng = if (hud.freeCamEnabled) hud.freeCamAng else hud.playerAng
            conePath.reset()
            conePath.moveTo(viewX * sc, viewY * sc)
            conePath.lineTo(
                (viewX + cos(viewAng - 0.42f) * 1560f) * sc,
                (viewY + sin(viewAng - 0.42f) * 1560f) * sc,
            )
            conePath.lineTo(
                (viewX + cos(viewAng + 0.42f) * 1560f) * sc,
                (viewY + sin(viewAng + 0.42f) * 1560f) * sc,
            )
            conePath.close()
            drawPath(conePath, (if (hud.freeCamEnabled) Amber else Cyan).copy(alpha = 0.36f))
            // Player marker
            drawCircle(Color.White, radius = 3.8f * density, center = Offset(hud.playerX * sc, hud.playerY * sc))
            drawCircle(Cyan, radius = 2.2f * density, center = Offset(hud.playerX * sc, hud.playerY * sc))
            if (hud.freeCamEnabled) {
                drawCircle(Color.White, radius = 3.6f * density, center = Offset(hud.freeCamX * sc, hud.freeCamZ * sc))
                drawCircle(Amber, radius = 2.2f * density, center = Offset(hud.freeCamX * sc, hud.freeCamZ * sc))
            }
        }
    }
}

@Composable
fun TacticalChip(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Foreground,
    borderColor: Color = TacticalBorder,
    backgroundColor: Color = TacticalGlass,
) {
    Surface(
        modifier = modifier,
        color = backgroundColor,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = text,
            color = textColor,
            fontFamily = RajdhaniFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun StatPill(value: String, label: String) {
    Surface(
        color = TacticalGlass,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, TacticalBorder),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                color = Amber,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 16.sp,
            )
            Text(
                text = label,
                color = Color(0xFFB3C2BC),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                letterSpacing = 0.6.sp,
            )
        }
    }
}

@Composable
fun AltitudeMeterCard(
    hud: GameHudSnapshot,
    modifier: Modifier = Modifier,
) {
    val maxAlt = hud.dropMaxAltMeters.coerceAtLeast(100)
    val altFrac = (hud.altitudeMeters.toFloat() / maxAlt).coerceIn(0f, 1f)
    val chuteFrac = (hud.autoChuteAltMeters.toFloat() / maxAlt).coerceIn(0.08f, 0.92f)
    val accentColor = when {
        hud.inPlane -> Amber
        hud.parachuteOpen && hud.altitudeMeters < 45 -> EmeraldLight
        hud.parachuteOpen -> Cyan
        hud.isDiving -> TacticalRedLight
        else -> Amber
    }
    val phaseLabel = stringResource(
        when {
            hud.inPlane -> R.string.hud_alt_plane
            hud.parachuteOpen -> R.string.hud_alt_chute
            hud.isDiving -> R.string.hud_dive
            else -> R.string.hud_alt_freefall
        },
    )

    Surface(
        modifier = modifier
            .width(66.dp)
            .testTag("hud_altitude_meter"),
        color = TacticalGlass,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = phaseLabel,
                color = accentColor,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 0.8.sp,
            )
            Text(
                text = "${hud.altitudeMeters}m",
                color = Foreground,
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(118.dp),
            ) {
                // Vertical track
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(12.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0x99000000))
                        .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(99.dp)),
                ) {
                    // Active altitude fill rising from ground (bottom)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(altFrac)
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(accentColor, accentColor.copy(alpha = 0.55f)),
                                ),
                            ),
                    )
                }
                // Tick marks + auto-open parachute threshold line
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Quarter elevation ticks
                    for (t in 1..3) {
                        val y = h * (1f - t * 0.25f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.35f),
                            start = Offset(0f, y),
                            end = Offset(w * 0.22f, y),
                            strokeWidth = 1.2f * density,
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.35f),
                            start = Offset(w * 0.78f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.2f * density,
                        )
                    }
                    // Auto-open parachute mark
                    val chuteY = h * (1f - chuteFrac)
                    drawLine(
                        color = Cyan,
                        start = Offset(0f, chuteY),
                        end = Offset(w, chuteY),
                        strokeWidth = 2.0f * density,
                    )
                    // Current altitude pointer chevron
                    val curY = h * (1f - altFrac)
                    drawCircle(
                        color = Color.White,
                        radius = 3.2f * density,
                        center = Offset(w * 0.5f, curY),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hud.inPlane) {
                    stringResource(R.string.hud_alt_gnd)
                } else {
                    stringResource(R.string.hud_alt_speed_fmt, hud.descentSpeedMps)
                },
                color = Color(0xFFD5E1DC),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
            )
        }
    }
}
