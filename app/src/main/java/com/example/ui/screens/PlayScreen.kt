package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Skateboarding
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlayerProfileEntity
import com.example.data.PowerUpKind
import com.example.game.GameEvent
import com.example.game.HudSnapshot
import com.example.game.MetroCanvas
import com.example.game.RenderFrameState
import com.example.game.RunPhase
import com.example.game.RunnerEngine
import com.example.ui.MetroViewModel
import com.example.ui.theme.CoinGold
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.GraffitiPink
import com.example.ui.theme.IndigoNight
import com.example.ui.theme.IndigoSurface
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.SunsetOrange
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun PlayScreen(
    profile: PlayerProfileEntity,
    viewModel: MetroViewModel,
    onExitHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 26.dp.toPx() }

    var runKey by remember { mutableIntStateOf(0) }
    var runSavedForKey by remember { mutableStateOf(false) }

    val engine = remember(runKey) {
        runSavedForKey = false
        RunnerEngine(profile = profile) { event ->
            viewModel.handleGameEvent(event)
            if (profile.hapticsEnabled) {
                when (event) {
                    GameEvent.HoverboardActivated,
                    GameEvent.HoverboardShieldUsed,
                    GameEvent.Crashed,
                    GameEvent.Stumbled -> haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    is GameEvent.PowerUpPicked -> haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    else -> Unit
                }
            }
        }
    }

    var renderFrame by remember(engine) { mutableStateOf(engine.snapshotRenderFrame()) }
    var hud by remember(engine) { mutableStateOf(engine.snapshotHud()) }

    // 60fps Choreographer-aligned game loop
    LaunchedEffect(engine) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    engine.update(dt)
                }
                lastNanos = frameNanos
                renderFrame = engine.snapshotRenderFrame()
                hud = engine.snapshotHud()
            }
        }
    }

    // Persist run once when crashed and user does not revive
    fun saveRunIfNeeded() {
        if (!runSavedForKey) {
            runSavedForKey = true
            val snap = engine.snapshotHud()
            viewModel.saveCompletedRun(
                score = snap.score,
                coinsEarned = snap.runCoins,
                distanceMeters = snap.distanceMeters,
                hoverboardsUsed = snap.hoverboardsUsedInRun,
                powerUpsCollected = snap.powerUpsCollectedInRun
            )
        }
    }

    BackHandler {
        when (hud.phase) {
            RunPhase.RUNNING -> {
                engine.pause()
                hud = engine.snapshotHud()
            }
            RunPhase.PAUSED -> {
                saveRunIfNeeded()
                onExitHome()
            }
            RunPhase.CRASHED -> {
                saveRunIfNeeded()
                onExitHome()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(engine) {
                detectTapGestures(
                    onDoubleTap = {
                        engine.activateHoverboard()
                    }
                )
            }
            .pointerInput(engine) {
                var accumX = 0f
                var accumY = 0f
                var gestureHandled = false
                detectDragGestures(
                    onDragStart = {
                        accumX = 0f
                        accumY = 0f
                        gestureHandled = false
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (gestureHandled) return@detectDragGestures
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        if (abs(accumX) > swipeThresholdPx || abs(accumY) > swipeThresholdPx) {
                            gestureHandled = true
                            if (abs(accumX) > abs(accumY)) {
                                if (accumX > 0f) engine.moveRight() else engine.moveLeft()
                            } else {
                                if (accumY < 0f) engine.jump() else engine.slide()
                            }
                        }
                    }
                )
            }
    ) {
        MetroCanvas(frame = renderFrame)

        // Active HUD Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top HUD Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Score & Multiplier Pill
                    Surface(
                        color = IndigoNight.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatNumber(hud.score),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Surface(
                                color = if (hud.doubleScoreRemaining > 0f) ElectricCyan else NeonAmber,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "x${hud.multiplier}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IndigoNight,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // Run Coins & Distance
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatBadge(
                            icon = Icons.Rounded.MonetizationOn,
                            value = hud.runCoins.toString(),
                            tint = CoinGold,
                            testTag = "hud_coins"
                        )
                        Surface(
                            color = IndigoNight.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${hud.distanceMeters} m",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFE0E7FF),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    // Active Power-Up Timers
                    PowerUpTimerColumn(hud = hud)
                }

                // Pause Button
                IconButton(
                    onClick = {
                        engine.pause()
                        hud = engine.snapshotHud()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(IndigoNight.copy(alpha = 0.80f))
                        .testTag("pause_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = stringResource(R.string.pause_title),
                        tint = Color.White
                    )
                }
            }

            // Chaser warning & Hoverboard quick activation
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = hud.chaserWarning && hud.phase == RunPhase.RUNNING,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        color = DangerRed.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.chaser_warning),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                }

                if (hud.phase == RunPhase.RUNNING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Hoverboard Quick Trigger
                        Surface(
                            onClick = { engine.activateHoverboard() },
                            enabled = hud.hoverboardStock > 0 && hud.hoverboardRemaining <= 0f,
                            color = if (hud.hoverboardRemaining > 0f) {
                                ElectricCyan.copy(alpha = 0.9f)
                            } else {
                                IndigoNight.copy(alpha = 0.82f)
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .border(
                                    1.dp,
                                    if (hud.hoverboardRemaining > 0f) Color.White else ElectricCyan.copy(alpha = 0.6f),
                                    RoundedCornerShape(18.dp)
                                )
                                .testTag("activate_hoverboard_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Skateboarding,
                                    contentDescription = stringResource(R.string.hoverboard_label),
                                    tint = if (hud.hoverboardRemaining > 0f) IndigoNight else ElectricCyan
                                )
                                Text(
                                    text = if (hud.hoverboardRemaining > 0f) {
                                        "AKTIF ${hud.hoverboardRemaining.toInt()}d"
                                    } else {
                                        "Board (${hud.hoverboardStock})"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (hud.hoverboardRemaining > 0f) IndigoNight else Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pause Modal Overlay
        if (hud.phase == RunPhase.PAUSED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IndigoNight.copy(alpha = 0.72f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = IndigoSurface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.pause_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Skor saat ini: ${formatNumber(hud.score)} • ${hud.runCoins} Koin",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                engine.resume()
                                hud = engine.snapshotHud()
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("resume_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldBoost, contentColor = IndigoNight)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.resume_game), style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                saveRunIfNeeded()
                                runKey++
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("restart_from_pause_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.restart_game), style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                saveRunIfNeeded()
                                onExitHome()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("exit_from_pause_button")
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.back_to_home), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Crash / Game Over Modal Overlay
        if (hud.phase == RunPhase.CRASHED) {
            val isNewRecord = hud.score > profile.highScore && hud.score > 0
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IndigoNight.copy(alpha = 0.80f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = IndigoSurface),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .border(1.5.dp, if (isNewRecord) CoinGold else GraffitiPink.copy(alpha = 0.6f), MaterialTheme.shapes.large)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isNewRecord) {
                            Surface(color = CoinGold, shape = RoundedCornerShape(50)) {
                                Text(
                                    text = stringResource(R.string.new_record_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IndigoNight,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.game_over_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        if (hud.crashReason.isNotBlank()) {
                            Text(
                                text = hud.crashReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SummaryStatBox("Skor", formatNumber(hud.score), ElectricCyan, Modifier.weight(1f))
                            SummaryStatBox("Koin", "+${hud.runCoins}", CoinGold, Modifier.weight(1f))
                            SummaryStatBox("Jarak", "${hud.distanceMeters}m", EmeraldBoost, Modifier.weight(1f))
                        }

                        // Revive option (if affordable in player wallet + run coins)
                        if (profile.coins >= hud.reviveCost && hud.revivesUsed < 2) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        if (viewModel.trySpendCoinsForRevive(hud.reviveCost)) {
                                            engine.revive()
                                            hud = engine.snapshotHud()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("revive_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = IndigoNight)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${stringResource(R.string.revive_button)} (${hud.reviveCost} Koin)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Button(
                            onClick = {
                                saveRunIfNeeded()
                                runKey++
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("play_again_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = SunsetOrange, contentColor = Color.White)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.play_again_button), style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                saveRunIfNeeded()
                                onExitHome()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("game_over_home_button")
                        ) {
                            Icon(Icons.Rounded.Home, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.back_to_home), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerUpTimerColumn(hud: HudSnapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (hud.magnetRemaining > 0f) {
            ActivePowerChip(
                icon = Icons.Rounded.MonetizationOn,
                label = "Magnet",
                fraction = (hud.magnetRemaining / hud.magnetMax).coerceIn(0f, 1f),
                color = PowerUpKind.MAGNET.accentColor
            )
        }
        if (hud.jetpackRemaining > 0f) {
            ActivePowerChip(
                icon = Icons.Rounded.RocketLaunch,
                label = "Jetpack",
                fraction = (hud.jetpackRemaining / hud.jetpackMax).coerceIn(0f, 1f),
                color = PowerUpKind.JETPACK.accentColor
            )
        }
        if (hud.sneakersRemaining > 0f) {
            ActivePowerChip(
                icon = Icons.Rounded.DirectionsRun,
                label = "Sepatu",
                fraction = (hud.sneakersRemaining / hud.sneakersMax).coerceIn(0f, 1f),
                color = PowerUpKind.SNEAKERS.accentColor
            )
        }
        if (hud.doubleScoreRemaining > 0f) {
            ActivePowerChip(
                icon = Icons.Rounded.Bolt,
                label = "2x Skor",
                fraction = (hud.doubleScoreRemaining / hud.doubleScoreMax).coerceIn(0f, 1f),
                color = PowerUpKind.DOUBLE_SCORE.accentColor
            )
        }
    }
}

@Composable
private fun ActivePowerChip(
    icon: ImageVector,
    label: String,
    fraction: Float,
    color: Color
) {
    Surface(
        color = IndigoNight.copy(alpha = 0.78f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = color, modifier = Modifier.size(16.dp))
            Column(modifier = Modifier.width(84.dp)) {
                Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White)
                LinearProgressIndicator(
                    progress = { fraction },
                    color = color,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                )
            }
        }
    }
}

@Composable
private fun SummaryStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = IndigoNight.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = accent)
        }
    }
}
