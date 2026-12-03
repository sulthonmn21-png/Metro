package com.example.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.data.PowerUpKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class Projected(val x: Float, val y: Float, val scale: Float)

private sealed interface DrawableItem {
    val sortZ: Float
    data class Obs(val value: TrackObstacle) : DrawableItem {
        override val sortZ: Float get() = value.zFront
    }
    data class Coin(val value: TrackCoin) : DrawableItem {
        override val sortZ: Float get() = value.z
    }
    data class Power(val value: TrackPowerUp) : DrawableItem {
        override val sortZ: Float get() = value.z
    }
}

private val TRAIN_BODY_COLORS = listOf(
    Color(0xFF0091EA),
    Color(0xFFFF5722),
    Color(0xFF00BFA5),
    Color(0xFFAA00FF)
)

private val TRAIN_STRIPE_COLORS = listOf(
    Color(0xFFFFD600),
    Color(0xFF00E5FF),
    Color(0xFFFF4081),
    Color(0xFF76FF03)
)

@Composable
fun MetroCanvas(
    frame: RenderFrameState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val shakeX = if (frame.screenShake > 0f) sin(frame.runCycle * 11f) * frame.screenShake * w * 0.018f else 0f
        val shakeY = if (frame.screenShake > 0f) cos(frame.runCycle * 13f) * frame.screenShake * h * 0.012f else 0f

        val horizonY = h * 0.33f + shakeY
        val centerX = w * 0.5f - frame.laneX * w * 0.048f + shakeX
        val cameraZ = -6.0f
        val camHeight = 1.52f + frame.playerY * 0.72f

        fun proj(laneCoord: Float, worldY: Float, worldZ: Float): Projected {
            val dz = (worldZ - cameraZ).coerceAtLeast(0.45f)
            val scale = 6.2f / dz
            val sx = centerX + (laneCoord * 0.305f * w) * scale
            val sy = horizonY + (camHeight - worldY) * (h * 0.33f) * scale
            return Projected(sx, sy, scale)
        }

        // 1. Sky & City Skyline
        drawSkyAndSkyline(w, h, horizonY, centerX, frame.distanceWorld)

        // 2. Ground Ballast, Side Walls, 3 Rail Tracks & Overhead Gantries
        drawTrackEnvironment(w, h, horizonY, frame.distanceWorld, ::proj)

        // 3. Depth-sorted world items (obstacles, coins, powerups)
        val drawList = ArrayList<DrawableItem>(
            frame.obstacles.size + frame.coins.size + frame.powerUps.size
        )
        for (o in frame.obstacles) {
            if (o.zFront < 126f && o.zBack > -5f) drawList.add(DrawableItem.Obs(o))
        }
        for (c in frame.coins) {
            if (!c.collected && c.z in -3f..122f) drawList.add(DrawableItem.Coin(c))
        }
        for (p in frame.powerUps) {
            if (!p.collected && p.z in -3f..122f) drawList.add(DrawableItem.Power(p))
        }
        drawList.sortByDescending { it.sortZ }

        for (item in drawList) {
            when (item) {
                is DrawableItem.Obs -> drawObstacle(item.value, w, ::proj)
                is DrawableItem.Coin -> drawCoin(item.value, frame.runCycle, w, ::proj)
                is DrawableItem.Power -> drawPowerUp(item.value, frame.runCycle, w, ::proj)
            }
        }

        // 4. Chaser Inspector & Guard Dog when stumbled
        if (frame.stumbleTimer > 0f) {
            drawChaser(frame, w, ::proj)
        }

        // 5. Runner Character (plus shadow, hoverboard, jetpack, magnet ring)
        drawRunner(frame, w, ::proj)

        // 6. Particles
        for (pt in frame.particles) {
            val p = proj(pt.x, pt.y, 0.1f)
            val alpha = (pt.life / pt.maxLife).coerceIn(0f, 1f)
            drawCircle(
                color = pt.color.copy(alpha = alpha),
                radius = pt.radius * p.scale,
                center = Offset(p.x, p.y)
            )
        }

        // 7. High-speed edge wind lines
        if (frame.speed > 32f || frame.jetpackTimer > 0f) {
            val intensity = ((frame.speed - 30f) / 20f).coerceIn(0.15f, 0.55f)
            for (i in 0 until 8) {
                val side = if (i % 2 == 0) 0.04f else 0.96f
                val yOff = ((frame.distanceWorld * 35f + i * 140f) % h)
                drawLine(
                    color = Color.White.copy(alpha = intensity * 0.45f),
                    start = Offset(w * side, yOff),
                    end = Offset(w * side, yOff + h * 0.08f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private fun DrawScope.drawSkyAndSkyline(
    w: Float,
    h: Float,
    horizonY: Float,
    centerX: Float,
    distanceWorld: Float
) {
    // Sunset / Dusk metro gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF121842),
                Color(0xFF3A236A),
                Color(0xFFD84359),
                Color(0xFFFF9E40)
            ),
            startY = 0f,
            endY = horizonY + h * 0.05f
        ),
        size = Size(w, horizonY + h * 0.06f)
    )

    // Glowing sun near vanishing horizon
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFF59D),
                Color(0xFFFFAB40).copy(alpha = 0.6f),
                Color.Transparent
            ),
            center = Offset(centerX, horizonY - h * 0.02f),
            radius = w * 0.28f
        ),
        radius = w * 0.28f,
        center = Offset(centerX, horizonY - h * 0.02f)
    )

    // Stylized city skyline silhouettes
    val buildingSpecs = listOf(
        0.00f to 0.16f, 0.08f to 0.22f, 0.17f to 0.13f, 0.25f to 0.24f,
        0.35f to 0.15f, 0.58f to 0.17f, 0.67f to 0.25f, 0.78f to 0.14f,
        0.86f to 0.21f, 0.93f to 0.16f
    )
    for ((idx, spec) in buildingSpecs.withIndex()) {
        val bx = spec.first * w + (centerX - w * 0.5f) * 0.15f
        val bw = w * 0.095f
        val bh = h * spec.second
        drawRect(
            color = if (idx % 2 == 0) Color(0xFF191D45) else Color(0xFF232559),
            topLeft = Offset(bx, horizonY - bh),
            size = Size(bw, bh + 4f)
        )
        // Lit windows
        val rows = 3
        for (r in 0 until rows) {
            val wy = horizonY - bh + 12f + r * 18f
            if (wy < horizonY - 12f) {
                drawRect(
                    color = Color(0xFFFFD54F).copy(alpha = 0.45f),
                    topLeft = Offset(bx + bw * 0.22f, wy),
                    size = Size(bw * 0.18f, 6f)
                )
                drawRect(
                    color = Color(0xFF00E5FF).copy(alpha = 0.35f),
                    topLeft = Offset(bx + bw * 0.58f, wy),
                    size = Size(bw * 0.18f, 6f)
                )
            }
        }
    }
}

private inline fun DrawScope.drawTrackEnvironment(
    w: Float,
    h: Float,
    horizonY: Float,
    distanceWorld: Float,
    proj: (Float, Float, Float) -> Projected
) {
    // Gravel track bed polygon
    val nearL = proj(-2.0f, 0f, -5.5f)
    val nearR = proj(2.0f, 0f, -5.5f)
    val farL = proj(-2.0f, 0f, 128f)
    val farR = proj(2.0f, 0f, 128f)

    val groundPath = Path().apply {
        moveTo(farL.x, farL.y)
        lineTo(farR.x, farR.y)
        lineTo(nearR.x, h)
        lineTo(nearL.x, h)
        close()
    }
    drawPath(
        path = groundPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF2B2E4A), Color(0xFF3A3D5C), Color(0xFF23253D)),
            startY = horizonY,
            endY = h
        )
    )

    // Left & Right Graffiti Brick Retaining Walls
    val wallTopNearL = proj(-1.72f, 2.2f, -5.5f)
    val wallBotNearL = proj(-1.72f, 0f, -5.5f)
    val wallTopFarL = proj(-1.72f, 2.2f, 128f)
    val wallBotFarL = proj(-1.72f, 0f, 128f)
    val leftWall = Path().apply {
        moveTo(0f, wallTopNearL.y.coerceAtLeast(0f))
        lineTo(wallTopFarL.x, wallTopFarL.y)
        lineTo(wallBotFarL.x, wallBotFarL.y)
        lineTo(wallBotNearL.x, h)
        lineTo(0f, h)
        close()
    }
    drawPath(leftWall, Color(0xFF272244))

    val wallTopNearR = proj(1.72f, 2.2f, -5.5f)
    val wallBotNearR = proj(1.72f, 0f, -5.5f)
    val wallTopFarR = proj(1.72f, 2.2f, 128f)
    val wallBotFarR = proj(1.72f, 0f, 128f)
    val rightWall = Path().apply {
        moveTo(w, wallTopNearR.y.coerceAtLeast(0f))
        lineTo(wallTopFarR.x, wallTopFarR.y)
        lineTo(wallBotFarR.x, wallBotFarR.y)
        lineTo(wallBotNearR.x, h)
        lineTo(w, h)
        close()
    }
    drawPath(rightWall, Color(0xFF272244))

    // Scrolling colorful graffiti stripes & wall pillars
    val pillarSpacing = 12f
    val pillarPhase = distanceWorld % pillarSpacing
    var pz = pillarSpacing - pillarPhase - 4f
    while (pz < 120f) {
        if (pz > -4f) {
            val lBot = proj(-1.70f, 0f, pz)
            val lTop = proj(-1.70f, 2.2f, pz)
            val rBot = proj(1.70f, 0f, pz)
            val rTop = proj(1.70f, 2.2f, pz)
            val pw = (4.5f * lBot.scale).coerceAtLeast(1.5f)
            drawLine(Color(0xFF17142C), Offset(lBot.x, lBot.y), Offset(lTop.x, lTop.y), strokeWidth = pw)
            drawLine(Color(0xFF17142C), Offset(rBot.x, rBot.y), Offset(rTop.x, rTop.y), strokeWidth = pw)

            // Neon graffiti accent strip on side walls
            val lMid = proj(-1.69f, 0.9f, pz)
            val lMid2 = proj(-1.69f, 0.9f, pz + 4.5f)
            drawLine(
                color = Color(0xFFFF2E7E).copy(alpha = 0.55f),
                start = Offset(lMid.x, lMid.y),
                end = Offset(lMid2.x, lMid2.y),
                strokeWidth = (6f * lMid.scale).coerceAtLeast(1.5f)
            )
            val rMid = proj(1.69f, 0.9f, pz)
            val rMid2 = proj(1.69f, 0.9f, pz + 4.5f)
            drawLine(
                color = Color(0xFF00E5FF).copy(alpha = 0.55f),
                start = Offset(rMid.x, rMid.y),
                end = Offset(rMid2.x, rMid2.y),
                strokeWidth = (6f * rMid.scale).coerceAtLeast(1.5f)
            )
        }
        pz += pillarSpacing
    }

    // Wooden sleepers across all 3 lanes
    val sleeperSpacing = 2.6f
    val sleeperPhase = distanceWorld % sleeperSpacing
    var sz = sleeperSpacing - sleeperPhase - 4f
    while (sz < 110f) {
        if (sz > -4.5f) {
            for (lane in -1..1) {
                val sl = proj(lane - 0.34f, 0.01f, sz)
                val sr = proj(lane + 0.34f, 0.01f, sz)
                drawLine(
                    color = Color(0xFF5D4037),
                    start = Offset(sl.x, sl.y),
                    end = Offset(sr.x, sr.y),
                    strokeWidth = (4.8f * sl.scale).coerceAtLeast(1.2f)
                )
            }
        }
        sz += sleeperSpacing
    }

    // Twin steel rails per lane
    for (lane in -1..1) {
        for (railOffset in listOf(-0.24f, 0.24f)) {
            val rNear = proj(lane + railOffset, 0.02f, -5f)
            val rFar = proj(lane + railOffset, 0.02f, 126f)
            drawLine(
                color = Color(0xFFB0BEC5),
                start = Offset(rNear.x, rNear.y),
                end = Offset(rFar.x, rFar.y),
                strokeWidth = 3.5f
            )
        }
    }

    // Overhead metro steel gantry arches
    val gantrySpacing = 22f
    val gantryPhase = distanceWorld % gantrySpacing
    var gz = gantrySpacing - gantryPhase
    while (gz < 115f) {
        if (gz > 0.5f) {
            val lg = proj(-1.66f, 2.35f, gz)
            val rg = proj(1.66f, 2.35f, gz)
            val lb = proj(-1.66f, 0f, gz)
            val rb = proj(1.66f, 0f, gz)
            val strokeW = (5.5f * lg.scale).coerceAtLeast(1.5f)
            drawLine(Color(0xFF1E2749), Offset(lb.x, lb.y), Offset(lg.x, lg.y), strokeWidth = strokeW)
            drawLine(Color(0xFF1E2749), Offset(rb.x, rb.y), Offset(rg.x, rg.y), strokeWidth = strokeW)
            drawLine(Color(0xFF283566), Offset(lg.x, lg.y), Offset(rg.x, rg.y), strokeWidth = strokeW * 1.15f)
        }
        gz += gantrySpacing
    }
}

private inline fun DrawScope.drawObstacle(
    obs: TrackObstacle,
    w: Float,
    proj: (Float, Float, Float) -> Projected
) {
    val lane = obs.lane.toFloat()
    when (obs.kind) {
        ObstacleKind.LOW_BARRIER -> {
            val bl = proj(lane - 0.38f, 0f, obs.zFront)
            val br = proj(lane + 0.38f, 0f, obs.zFront)
            val tl = proj(lane - 0.38f, 0.38f, obs.zFront)
            val tr = proj(lane + 0.38f, 0.38f, obs.zFront)
            // Legs
            drawLine(Color(0xFFCFD8DC), Offset(bl.x, bl.y), Offset(tl.x, tl.y), strokeWidth = (6f * bl.scale).coerceAtLeast(2f))
            drawLine(Color(0xFFCFD8DC), Offset(br.x, br.y), Offset(tr.x, tr.y), strokeWidth = (6f * br.scale).coerceAtLeast(2f))
            // Striped barrier board
            val boardH = (bl.y - tl.y) * 0.58f
            val path = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(tr.x, tr.y + boardH)
                lineTo(tl.x, tl.y + boardH)
                close()
            }
            drawPath(path, Color(0xFFFF3D57))
            // White diagonal hazard stripes
            val midX = (tl.x + tr.x) * 0.5f
            drawLine(
                color = Color.White,
                start = Offset(tl.x + (tr.x - tl.x) * 0.25f, tl.y + boardH * 0.15f),
                end = Offset(tl.x + (tr.x - tl.x) * 0.38f, tl.y + boardH * 0.85f),
                strokeWidth = (6f * tl.scale).coerceAtLeast(2f)
            )
            drawLine(
                color = Color.White,
                start = Offset(midX + (tr.x - tl.x) * 0.12f, tl.y + boardH * 0.15f),
                end = Offset(midX + (tr.x - tl.x) * 0.25f, tl.y + boardH * 0.85f),
                strokeWidth = (6f * tl.scale).coerceAtLeast(2f)
            )
        }

        ObstacleKind.HIGH_BARRIER -> {
            val bl = proj(lane - 0.40f, 0f, obs.zFront)
            val br = proj(lane + 0.40f, 0f, obs.zFront)
            val tl = proj(lane - 0.40f, 1.02f, obs.zFront)
            val tr = proj(lane + 0.40f, 1.02f, obs.zFront)
            val midL = proj(lane - 0.40f, 0.48f, obs.zFront)
            val midR = proj(lane + 0.40f, 0.48f, obs.zFront)
            // Tall side posts
            drawLine(Color(0xFF90A4AE), Offset(bl.x, bl.y), Offset(tl.x, tl.y), strokeWidth = (6f * bl.scale).coerceAtLeast(2f))
            drawLine(Color(0xFF90A4AE), Offset(br.x, br.y), Offset(tr.x, tr.y), strokeWidth = (6f * br.scale).coerceAtLeast(2f))
            // Overhead warning sign panel (slide under!)
            val signPath = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(midR.x, midR.y)
                lineTo(midL.x, midL.y)
                close()
            }
            drawPath(signPath, Color(0xFFFFAB00))
            drawPath(signPath, Color(0xFF1A1A2E), style = Stroke(width = (3f * tl.scale).coerceAtLeast(1.2f)))
            // Down-arrow chevron indicating SLIDE
            val cx = (tl.x + tr.x) * 0.5f
            val cy = (tl.y + midL.y) * 0.5f
            val arrW = (tr.x - tl.x) * 0.18f
            val arrH = (midL.y - tl.y) * 0.24f
            val arrow = Path().apply {
                moveTo(cx - arrW, cy - arrH)
                lineTo(cx, cy + arrH)
                lineTo(cx + arrW, cy - arrH)
            }
            drawPath(arrow, Color(0xFF141830), style = Stroke(width = (4f * tl.scale).coerceAtLeast(1.5f), cap = StrokeCap.Round))
        }

        ObstacleKind.TALL_BARRIER -> {
            val bl = proj(lane - 0.39f, 0f, obs.zFront)
            val br = proj(lane + 0.39f, 0f, obs.zFront)
            val tl = proj(lane - 0.39f, 0.98f, obs.zFront)
            val tr = proj(lane + 0.39f, 0.98f, obs.zFront)
            val panel = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            drawPath(panel, Color(0xFFD50000))
            drawPath(panel, Color(0xFFFFD600), style = Stroke(width = (3.5f * bl.scale).coerceAtLeast(1.2f)))
            drawLine(Color(0xFFFFD600), Offset(tl.x, tl.y), Offset(br.x, br.y), strokeWidth = (3f * bl.scale).coerceAtLeast(1.2f))
            drawLine(Color(0xFFFFD600), Offset(tr.x, tr.y), Offset(bl.x, bl.y), strokeWidth = (3f * bl.scale).coerceAtLeast(1.2f))
        }

        ObstacleKind.PARKED_TRAIN,
        ObstacleKind.MOVING_TRAIN,
        ObstacleKind.RAMP_TRAIN -> {
            val bodyColor = TRAIN_BODY_COLORS[obs.colorIndex % TRAIN_BODY_COLORS.size]
            val stripeColor = TRAIN_STRIPE_COLORS[obs.colorIndex % TRAIN_STRIPE_COLORS.size]
            val isRamp = obs.kind == ObstacleKind.RAMP_TRAIN
            val bodyStartZ = if (isRamp) obs.zFront + RunnerEngine.RAMP_LENGTH else obs.zFront
            val zEnd = obs.zBack.coerceAtMost(128f)
            val zStartVis = bodyStartZ.coerceAtLeast(-4.5f)

            if (zStartVis < zEnd) {
                val fBL = proj(lane - 0.42f, 0f, zStartVis)
                val fBR = proj(lane + 0.42f, 0f, zStartVis)
                val fTL = proj(lane - 0.42f, RunnerEngine.TRAIN_HEIGHT, zStartVis)
                val fTR = proj(lane + 0.42f, RunnerEngine.TRAIN_HEIGHT, zStartVis)

                val bBL = proj(lane - 0.42f, 0f, zEnd)
                val bBR = proj(lane + 0.42f, 0f, zEnd)
                val bTL = proj(lane - 0.42f, RunnerEngine.TRAIN_HEIGHT, zEnd)
                val bTR = proj(lane + 0.42f, RunnerEngine.TRAIN_HEIGHT, zEnd)

                // Visible side face depending on lane relative to center
                if (obs.lane <= 0) {
                    val rightSide = Path().apply {
                        moveTo(fTR.x, fTR.y)
                        lineTo(bTR.x, bTR.y)
                        lineTo(bBR.x, bBR.y)
                        lineTo(fBR.x, fBR.y)
                        close()
                    }
                    drawPath(rightSide, bodyColor.copy(alpha = 0.85f))
                }
                if (obs.lane >= 0) {
                    val leftSide = Path().apply {
                        moveTo(fTL.x, fTL.y)
                        lineTo(bTL.x, bTL.y)
                        lineTo(bBL.x, bBL.y)
                        lineTo(fBL.x, fBL.y)
                        close()
                    }
                    drawPath(leftSide, bodyColor.copy(alpha = 0.85f))
                }

                // Roof surface
                val roof = Path().apply {
                    moveTo(fTL.x, fTL.y)
                    lineTo(fTR.x, fTR.y)
                    lineTo(bTR.x, bTR.y)
                    lineTo(bTL.x, bTL.y)
                    close()
                }
                drawPath(roof, Color(0xFFECEFF1))
                drawPath(roof, Color(0xFF90A4AE), style = Stroke(width = 1.5f))

                // Front cab face (only if bodyStartZ >= -4)
                if (bodyStartZ > -4f) {
                    val front = Path().apply {
                        moveTo(fTL.x, fTL.y)
                        lineTo(fTR.x, fTR.y)
                        lineTo(fBR.x, fBR.y)
                        lineTo(fBL.x, fBL.y)
                        close()
                    }
                    drawPath(front, bodyColor)

                    val fw = fTR.x - fTL.x
                    val fh = fBL.y - fTL.y

                    // Windshield
                    drawRoundRect(
                        color = Color(0xFF10203A),
                        topLeft = Offset(fTL.x + fw * 0.12f, fTL.y + fh * 0.14f),
                        size = Size(fw * 0.76f, fh * 0.36f),
                        cornerRadius = CornerRadius(6f * fTL.scale, 6f * fTL.scale)
                    )
                    // Destination neon strip
                    drawRect(
                        color = stripeColor,
                        topLeft = Offset(fTL.x + fw * 0.15f, fTL.y + fh * 0.56f),
                        size = Size(fw * 0.70f, fh * 0.10f)
                    )
                    // Dual headlights (brighter glow for MOVING_TRAIN!)
                    val lightColor = if (obs.kind == ObstacleKind.MOVING_TRAIN) Color(0xFFFFFF8D) else Color(0xFFFFECB3)
                    val lightRadius = (fw * 0.085f).coerceAtLeast(2f)
                    drawCircle(lightColor, lightRadius, Offset(fTL.x + fw * 0.22f, fTL.y + fh * 0.78f))
                    drawCircle(lightColor, lightRadius, Offset(fTL.x + fw * 0.78f, fTL.y + fh * 0.78f))
                    if (obs.kind == ObstacleKind.MOVING_TRAIN) {
                        drawCircle(
                            color = Color(0xFFFFEA00).copy(alpha = 0.28f),
                            radius = lightRadius * 2.8f,
                            center = Offset(fTL.x + fw * 0.22f, fTL.y + fh * 0.78f)
                        )
                        drawCircle(
                            color = Color(0xFFFFEA00).copy(alpha = 0.28f),
                            radius = lightRadius * 2.8f,
                            center = Offset(fTL.x + fw * 0.78f, fTL.y + fh * 0.78f)
                        )
                    }
                }
            }

            // Draw sloped climbable ramp on front of RAMP_TRAIN
            if (isRamp && obs.zFront > -4.5f) {
                val rampStartZ = obs.zFront.coerceAtLeast(-4.5f)
                val rFL = proj(lane - 0.39f, 0.02f, rampStartZ)
                val rFR = proj(lane + 0.39f, 0.02f, rampStartZ)
                val rBL = proj(lane - 0.39f, RunnerEngine.TRAIN_HEIGHT, obs.zFront + RunnerEngine.RAMP_LENGTH)
                val rBR = proj(lane + 0.39f, RunnerEngine.TRAIN_HEIGHT, obs.zFront + RunnerEngine.RAMP_LENGTH)

                val rampPath = Path().apply {
                    moveTo(rFL.x, rFL.y)
                    lineTo(rFR.x, rFR.y)
                    lineTo(rBR.x, rBR.y)
                    lineTo(rBL.x, rBL.y)
                    close()
                }
                drawPath(rampPath, Color(0xFFFF9100))
                drawPath(rampPath, Color(0xFFFFE57F), style = Stroke(width = (3f * rFL.scale).coerceAtLeast(1.2f)))
            }
        }
    }
}

private inline fun DrawScope.drawCoin(
    coin: TrackCoin,
    runCycle: Float,
    w: Float,
    proj: (Float, Float, Float) -> Projected
) {
    val bob = sin(runCycle * 1.4f + coin.id * 0.7f) * 0.04f
    val p = proj(coin.laneX, coin.y + bob, coin.z)
    val spinFactor = abs(cos(runCycle * 1.8f + coin.id * 0.5f)).coerceAtLeast(0.26f)
    val r = (w * 0.036f * p.scale).coerceAtLeast(2.5f)
    drawOval(
        color = Color(0xFFFFB300),
        topLeft = Offset(p.x - r * spinFactor, p.y - r),
        size = Size(r * 2f * spinFactor, r * 2f)
    )
    drawOval(
        color = Color(0xFFFFF176),
        topLeft = Offset(p.x - r * 0.65f * spinFactor, p.y - r * 0.65f),
        size = Size(r * 1.3f * spinFactor, r * 1.3f)
    )
}

private inline fun DrawScope.drawPowerUp(
    pu: TrackPowerUp,
    runCycle: Float,
    w: Float,
    proj: (Float, Float, Float) -> Projected
) {
    val bob = sin(runCycle * 1.6f + pu.id) * 0.07f
    val p = proj(pu.lane.toFloat(), pu.y + bob, pu.z)
    val r = (w * 0.062f * p.scale).coerceAtLeast(5f)

    // Outer halo
    drawCircle(
        color = pu.kind.accentColor.copy(alpha = 0.28f),
        radius = r * 1.55f,
        center = Offset(p.x, p.y)
    )
    // Core badge
    drawCircle(
        color = pu.kind.accentColor,
        radius = r,
        center = Offset(p.x, p.y)
    )
    drawCircle(
        color = Color.White,
        radius = r,
        center = Offset(p.x, p.y),
        style = Stroke(width = (2.5f * p.scale).coerceAtLeast(1f))
    )

    // Crisp icon glyph inside
    when (pu.kind) {
        PowerUpKind.MAGNET -> {
            drawArc(
                color = Color.White,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(p.x - r * 0.45f, p.y - r * 0.45f),
                size = Size(r * 0.9f, r * 0.9f),
                style = Stroke(width = (3.2f * p.scale).coerceAtLeast(1.5f), cap = StrokeCap.Round)
            )
        }
        PowerUpKind.JETPACK -> {
            val flame = Path().apply {
                moveTo(p.x, p.y - r * 0.55f)
                lineTo(p.x + r * 0.4f, p.y + r * 0.4f)
                lineTo(p.x - r * 0.4f, p.y + r * 0.4f)
                close()
            }
            drawPath(flame, Color.White)
        }
        PowerUpKind.SNEAKERS -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(p.x - r * 0.48f, p.y - r * 0.2f),
                size = Size(r * 0.96f, r * 0.5f),
                cornerRadius = CornerRadius(r * 0.25f, r * 0.25f)
            )
        }
        PowerUpKind.DOUBLE_SCORE -> {
            drawLine(
                color = Color.White,
                start = Offset(p.x - r * 0.35f, p.y - r * 0.35f),
                end = Offset(p.x + r * 0.35f, p.y + r * 0.35f),
                strokeWidth = (3.5f * p.scale).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset(p.x + r * 0.35f, p.y - r * 0.35f),
                end = Offset(p.x - r * 0.35f, p.y + r * 0.35f),
                strokeWidth = (3.5f * p.scale).coerceAtLeast(1.5f),
                cap = StrokeCap.Round
            )
        }
    }
}

private inline fun DrawScope.drawChaser(
    frame: RenderFrameState,
    w: Float,
    proj: (Float, Float, Float) -> Projected
) {
    val p = proj(frame.laneX - 0.14f, 0f, -1.55f)
    val dogP = proj(frame.laneX + 0.28f, 0f, -1.35f)
    val s = w * 0.085f * p.scale
    val stride = sin(frame.runCycle * 2.2f)

    // Inspector silhouette
    drawCircle(Color(0xFFFFCC80), s * 0.26f, Offset(p.x, p.y - s * 1.15f))
    drawRoundRect(
        color = Color(0xFF1A237E),
        topLeft = Offset(p.x - s * 0.32f, p.y - s * 1.44f),
        size = Size(s * 0.64f, s * 0.18f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    drawRoundRect(
        color = Color(0xFF283593),
        topLeft = Offset(p.x - s * 0.34f, p.y - s * 0.90f),
        size = Size(s * 0.68f, s * 0.56f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawLine(
        color = Color(0xFF1A237E),
        start = Offset(p.x - s * 0.16f, p.y - s * 0.35f),
        end = Offset(p.x - s * 0.22f, p.y + stride * s * 0.12f),
        strokeWidth = s * 0.18f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = Color(0xFF1A237E),
        start = Offset(p.x + s * 0.16f, p.y - s * 0.35f),
        end = Offset(p.x + s * 0.22f, p.y - stride * s * 0.12f),
        strokeWidth = s * 0.18f,
        cap = StrokeCap.Round
    )

    // Guard dog beside inspector
    val ds = w * 0.055f * dogP.scale
    drawRoundRect(
        color = Color(0xFF8D6E63),
        topLeft = Offset(dogP.x - ds * 0.35f, dogP.y - ds * 0.55f),
        size = Size(ds * 0.7f, ds * 0.42f),
        cornerRadius = CornerRadius(8f, 8f)
    )
    drawCircle(Color(0xFF6D4C41), ds * 0.22f, Offset(dogP.x, dogP.y - ds * 0.68f))
}

private inline fun DrawScope.drawRunner(
    frame: RenderFrameState,
    w: Float,
    proj: (Float, Float, Float) -> Projected
) {
    // Ground shadow directly beneath player
    val shadowProj = proj(frame.laneX, 0.02f, 0f)
    val shadowScale = (1f - frame.playerY * 0.22f).coerceIn(0.45f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = 0.35f * shadowScale),
        topLeft = Offset(shadowProj.x - w * 0.065f * shadowScale, shadowProj.y - 8f * shadowScale),
        size = Size(w * 0.13f * shadowScale, 16f * shadowScale)
    )

    // Blinking when invulnerable after revive/shield break
    if (frame.invulnerableTimer > 0f && ((frame.invulnerableTimer * 14f).toInt() % 2 == 0)) {
        return
    }

    val foot = proj(frame.laneX, frame.playerY, 0f)
    val unit = w * 0.11f * foot.scale
    val stride = if (frame.playerY > 0.12f && frame.hoverboardTimer <= 0f && frame.jetpackTimer <= 0f) {
        0.7f
    } else {
        sin(frame.runCycle * 1.9f)
    }

    rotate(degrees = frame.leanAngle * 24f, pivot = Offset(foot.x, foot.y - unit * 0.6f)) {
        // Active Magnet energy ring
        if (frame.magnetTimer > 0f) {
            drawCircle(
                color = Color(0xFFFF2E7E).copy(alpha = 0.22f),
                radius = unit * 1.15f,
                center = Offset(foot.x, foot.y - unit * 0.85f)
            )
            drawCircle(
                color = Color(0xFFFF2E7E).copy(alpha = 0.7f),
                radius = unit * 1.15f,
                center = Offset(foot.x, foot.y - unit * 0.85f),
                style = Stroke(width = 3f)
            )
        }

        // Hoverboard deck under feet
        if (frame.hoverboardTimer > 0f) {
            drawOval(
                color = frame.board.glowColor.copy(alpha = 0.35f),
                topLeft = Offset(foot.x - unit * 0.72f, foot.y - unit * 0.24f),
                size = Size(unit * 1.44f, unit * 0.42f)
            )
            drawRoundRect(
                color = frame.board.deckColor,
                topLeft = Offset(foot.x - unit * 0.56f, foot.y - unit * 0.16f),
                size = Size(unit * 1.12f, unit * 0.22f),
                cornerRadius = CornerRadius(unit * 0.12f, unit * 0.12f)
            )
            drawRoundRect(
                color = frame.board.trimColor,
                topLeft = Offset(foot.x - unit * 0.56f, foot.y - unit * 0.16f),
                size = Size(unit * 1.12f, unit * 0.22f),
                cornerRadius = CornerRadius(unit * 0.12f, unit * 0.12f),
                style = Stroke(width = 3f)
            )
        }

        val crouchScale = if (frame.isRolling) 0.48f else 1.0f
        val bodyBaseY = foot.y - if (frame.hoverboardTimer > 0f) unit * 0.18f else 0f

        // Legs & Sneakers
        val legLen = unit * 0.52f * crouchScale
        val shoeColor = if (frame.sneakersTimer > 0f) Color(0xFF00E676) else frame.character.accentColor
        val lFootY = bodyBaseY - (if (frame.hoverboardTimer > 0f) 0f else (stride.coerceAtLeast(0f) * unit * 0.14f))
        val rFootY = bodyBaseY - (if (frame.hoverboardTimer > 0f) 0f else ((-stride).coerceAtLeast(0f) * unit * 0.14f))

        drawLine(
            color = Color(0xFF1A2348),
            start = Offset(foot.x - unit * 0.16f, bodyBaseY - legLen),
            end = Offset(foot.x - unit * 0.20f, lFootY - unit * 0.08f),
            strokeWidth = unit * 0.18f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFF1A2348),
            start = Offset(foot.x + unit * 0.16f, bodyBaseY - legLen),
            end = Offset(foot.x + unit * 0.20f, rFootY - unit * 0.08f),
            strokeWidth = unit * 0.18f,
            cap = StrokeCap.Round
        )
        // Shoes
        drawRoundRect(
            color = shoeColor,
            topLeft = Offset(foot.x - unit * 0.31f, lFootY - unit * 0.12f),
            size = Size(unit * 0.24f, unit * 0.13f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = shoeColor,
            topLeft = Offset(foot.x + unit * 0.07f, rFootY - unit * 0.12f),
            size = Size(unit * 0.24f, unit * 0.13f),
            cornerRadius = CornerRadius(6f, 6f)
        )

        // Jetpack twin thrusters behind torso
        if (frame.jetpackTimer > 0f) {
            val packTop = bodyBaseY - legLen - unit * 0.55f * crouchScale
            drawRoundRect(
                color = Color(0xFF37474F),
                topLeft = Offset(foot.x - unit * 0.42f, packTop),
                size = Size(unit * 0.22f, unit * 0.52f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = Color(0xFF37474F),
                topLeft = Offset(foot.x + unit * 0.20f, packTop),
                size = Size(unit * 0.22f, unit * 0.52f),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }

        // Hoodie Torso
        val torsoH = unit * 0.64f * crouchScale
        val torsoTop = bodyBaseY - legLen - torsoH
        drawRoundRect(
            color = frame.character.jacketColor,
            topLeft = Offset(foot.x - unit * 0.34f, torsoTop),
            size = Size(unit * 0.68f, torsoH),
            cornerRadius = CornerRadius(unit * 0.16f, unit * 0.16f)
        )
        // Backpack / Jacket accent stripe
        drawRoundRect(
            color = frame.character.accentColor,
            topLeft = Offset(foot.x - unit * 0.18f, torsoTop + torsoH * 0.18f),
            size = Size(unit * 0.36f, torsoH * 0.55f),
            cornerRadius = CornerRadius(unit * 0.10f, unit * 0.10f)
        )

        // Pumping Arms
        val armSwing = stride * unit * 0.18f
        drawLine(
            color = frame.character.jacketColor,
            start = Offset(foot.x - unit * 0.34f, torsoTop + torsoH * 0.2f),
            end = Offset(foot.x - unit * 0.48f, torsoTop + torsoH * 0.72f - armSwing),
            strokeWidth = unit * 0.14f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = frame.character.jacketColor,
            start = Offset(foot.x + unit * 0.34f, torsoTop + torsoH * 0.2f),
            end = Offset(foot.x + unit * 0.48f, torsoTop + torsoH * 0.72f + armSwing),
            strokeWidth = unit * 0.14f,
            cap = StrokeCap.Round
        )

        // Head & Street Cap
        val headY = torsoTop - unit * 0.25f
        drawCircle(
            color = Color(0xFFFFCC80),
            radius = unit * 0.26f,
            center = Offset(foot.x, headY)
        )
        drawArc(
            color = frame.character.capColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(foot.x - unit * 0.28f, headY - unit * 0.29f),
            size = Size(unit * 0.56f, unit * 0.42f)
        )
    }
}
