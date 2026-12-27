package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.Difficulty
import com.example.game.GameConfig
import com.example.game.LifetimeStats
import com.example.ui.components.StatPill
import com.example.ui.components.TacticalChip
import com.example.ui.theme.Amber
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberLight
import com.example.ui.theme.Foreground
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.OnAmber
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlass

@Composable
fun LobbyOverlay(
    config: GameConfig,
    stats: LifetimeStats,
    onToggleFpp: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onDeploy: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0.0f to Color(0xD108100E),
                    0.55f to Color(0x4708100E),
                    1.0f to Color(0x8F08100E),
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TacticalChip(text = config.name.ifBlank { "GHOST_01" })
                    StatPill(value = stats.wins.toString(), label = stringResource(R.string.stat_wins))
                    StatPill(value = stats.kills.toString(), label = stringResource(R.string.stat_kills))
                    StatPill(
                        value = if (stats.bestRank > 0) "#${stats.bestRank}" else "-",
                        label = stringResource(R.string.stat_best),
                    )
                }

                val cdCam = stringResource(R.string.cd_camera_mode)
                val cdSettings = stringResource(R.string.cd_settings)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = TacticalGlass,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TacticalBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onToggleFpp)
                            .semantics { contentDescription = cdCam }
                            .testTag("lobby_camera_toggle"),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(if (config.fpp) R.string.cam_fpp else R.string.cam_tpp),
                                color = Foreground,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.sp,
                            )
                        }
                    }

                    Surface(
                        color = TacticalGlass,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TacticalBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenSettings)
                            .semantics { contentDescription = cdSettings }
                            .testTag("lobby_settings_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = Foreground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Center-left hero title over live 3D island orbit
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = Amber.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.65f)),
                ) {
                    Text(
                        text = stringResource(R.string.badge_royale),
                        color = AmberLight,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.4.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.title_battleground),
                    color = Foreground,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 48.sp,
                    lineHeight = 46.sp,
                    letterSpacing = 3.sp,
                )
                Text(
                    text = stringResource(R.string.lobby_desc),
                    color = Muted,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }

            // Bottom bar: difficulty selector + DEPLOY button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Difficulty.entries.forEach { diff ->
                        val selected = diff == config.diff
                        Surface(
                            color = if (selected) Amber else TacticalGlass,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color.White else TacticalBorder,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectDifficulty(diff) }
                                .testTag("diff_${diff.key}"),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(diff.labelRes),
                                    color = if (selected) OnAmber else Foreground,
                                    fontFamily = RajdhaniFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    letterSpacing = 1.sp,
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onDeploy,
                    contentPadding = PaddingValues(0.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, Color.White.copy(alpha = 0.88f)),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .heightIn(min = 54.dp)
                        .testTag("deploy_button"),
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(listOf(AmberLight, Amber, AmberDark))
                            )
                            .padding(horizontal = 28.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = OnAmber,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = stringResource(R.string.btn_deploy),
                                color = OnAmber,
                                fontFamily = RajdhaniFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                letterSpacing = 1.8.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
