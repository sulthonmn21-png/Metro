package com.example

import com.example.data.PlayerProfileEntity
import com.example.game.ObstacleKind
import com.example.game.RunPhase
import com.example.game.RunnerEngine
import com.example.game.TrackObstacle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunnerEngineTest {

    @Test
    fun laneSwitchingStaysWithinBounds() {
        val engine = RunnerEngine(PlayerProfileEntity()) {}
        assertEquals(0, engine.targetLane)

        engine.moveLeft()
        assertEquals(-1, engine.targetLane)
        engine.moveLeft()
        assertEquals(-1, engine.targetLane)

        engine.moveRight()
        assertEquals(0, engine.targetLane)
        engine.moveRight()
        assertEquals(1, engine.targetLane)
        engine.moveRight()
        assertEquals(1, engine.targetLane)
    }

    @Test
    fun jumpAndSlideUpdateVerticalState() {
        val engine = RunnerEngine(PlayerProfileEntity()) {}
        engine.jump()
        engine.update(0.05f)
        assertTrue(engine.playerY > 0.1f)

        engine.slide()
        assertTrue(engine.rollTimer > 0f)
    }

    @Test
    fun hoverboardAbsorbsCollisionAndKeepsRunning() {
        val engine = RunnerEngine(PlayerProfileEntity(hoverboardCount = 2)) {}
        val activated = engine.activateHoverboard()
        assertTrue(activated)
        assertEquals(1, engine.hoverboardStock)

        engine.obstacles.clear()
        engine.obstacles.add(
            TrackObstacle(
                id = 999L,
                lane = 0,
                zFront = 0.2f,
                length = 1.0f,
                kind = ObstacleKind.TALL_BARRIER
            )
        )
        engine.update(0.016f)

        assertEquals(RunPhase.RUNNING, engine.phase)
        assertTrue(engine.invulnerableTimer > 0f)
    }

    @Test
    fun collisionWithoutHoverboardTriggersCrashedAndReviveWorks() {
        val engine = RunnerEngine(PlayerProfileEntity(hoverboardCount = 0)) {}
        engine.obstacles.clear()
        engine.obstacles.add(
            TrackObstacle(
                id = 1000L,
                lane = 0,
                zFront = 0.2f,
                length = 1.0f,
                kind = ObstacleKind.TALL_BARRIER
            )
        )
        engine.update(0.016f)

        assertEquals(RunPhase.CRASHED, engine.phase)
        assertTrue(engine.revive())
        assertEquals(RunPhase.RUNNING, engine.phase)
        assertTrue(engine.invulnerableTimer > 0f)
    }
}
