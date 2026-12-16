package com.example

import com.example.game.GameEngine
import com.example.game.GameStatus
import com.example.game.LevelCatalog
import com.example.game.SpookySoundEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

  @Test
  fun levelCatalogHas15DistinctLevelsWithIncreasingSpeed() {
    assertEquals(15, LevelCatalog.levels.size)
    for (i in 1 until LevelCatalog.levels.size) {
      assertTrue(LevelCatalog.levels[i].scrollSpeed > LevelCatalog.levels[i - 1].scrollSpeed)
    }
  }

  @Test
  fun weaponUpgradesScaleWithGreenMoneyCollected() {
    assertEquals(1, GameEngine.computeTier(0))
    assertEquals(2, GameEngine.computeTier(2))
    assertEquals(3, GameEngine.computeTier(5))
    assertEquals(4, GameEngine.computeTier(9))
    assertEquals(5, GameEngine.computeTier(14))
  }

  @Test
  fun initialHealthHas4HeartsAnd2LivesAndScrollMovesContinuously() {
    val sound = SpookySoundEngine().apply { isMuted = true }
    val engine = GameEngine(LevelCatalog.forLevel(1), sound)
    val before = engine.snapshot()
    assertEquals(4.0f, before.hearts, 0.001f)
    assertEquals(2, before.lives)
    assertEquals(GameStatus.PLAYING, before.status)

    engine.onTapBoost()
    engine.update(0.03f)
    val after = engine.snapshot()
    assertTrue(after.scrollOffset > before.scrollOffset)
    assertTrue(after.distanceProgress > before.distanceProgress)
    assertTrue(after.playerVy < 0f)
  }
}
