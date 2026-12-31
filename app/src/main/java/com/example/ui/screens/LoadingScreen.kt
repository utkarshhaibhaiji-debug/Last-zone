package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.LoadingState
import com.example.ui.theme.Amber
import com.example.ui.theme.Foreground
import com.example.ui.theme.Gold
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.Muted
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.TacticalBorder
import com.example.ui.theme.TacticalGlassStrong
import kotlin.math.roundToInt

/**
 * Full-screen startup loading overlay backed by real shader, texture, mesh,
 * and world-batching progress from the OpenGL render thread.
 */
@Composable
fun LoadingScreen(
    loading: LoadingState,
    modifier: Modifier = Modifier,
) {
    val target = loading.progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "startup_loading_progress",
    )
    val pct = (animatedProgress * 100f).roundToInt().coerceIn(0, 100)

    AnimatedVisibility(
        visible = !loading.isReady,
        exit = fadeOut(animationSpec = tween(durationMillis = 320)),
        modifier = modifier,
    ) {
        val bgBrush = remember {
            Brush.verticalGradient(
                0.0f to Color(0xFF0A1118),
                0.55f to Color(0xFF14202C),
                0.85f to Color(0xFF1E2A33),
                1.0f to Color(0xFF11161C),
            )
        }
        val barFillBrush = remember {
            Brush.horizontalGradient(
                listOf(Amber, Gold),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                    }
                }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 20.dp)
                .testTag("loading_screen"),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    color = Amber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, Amber.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = stringResource(R.string.loading_subtitle),
                        color = Amber,
                        fontFamily = RajdhaniFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 2.2.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    color = Foreground,
                    fontFamily = RajdhaniFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 40.sp,
                    lineHeight = 42.sp,
                    letterSpacing = 2.6.sp,
                )
            }

            Surface(
                color = TacticalGlassStrong,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, TacticalBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = loading.stage,
                            color = Muted,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                                .testTag("loading_status_text"),
                        )
                        Text(
                            text = stringResource(R.string.loading_percent_fmt, pct),
                            color = Amber,
                            fontFamily = RajdhaniFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.testTag("loading_percent_text"),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xB3000000))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(99.dp))
                            .semantics {
                                progressBarRangeInfo = ProgressBarRangeInfo(animatedProgress, 0f..1f)
                            }
                            .testTag("loading_progress_bar"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                                .clip(RoundedCornerShape(99.dp))
                                .background(barFillBrush),
                        )
                    }
                }
            }
        }
    }
}
