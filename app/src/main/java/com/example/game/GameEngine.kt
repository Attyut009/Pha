package com.example.game

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class BubbleType {
  GREEN_MONEY,
  RED_BOMB,
  BLUE_GHOST,
  YELLOW_SIZE,
  ORANGE_CLONE
}

enum class ObstacleKind {
  TOP_SPIRE,
  BOTTOM_SPIRE,
  FLOATING_PILLAR,
  SPINNING_GEAR
}

enum class GameStatus {
  PLAYING,
  PAUSED,
  LEVEL_COMPLETE,
  GAME_OVER
}

data class BubbleEntity(
  val id: Long,
  val type: BubbleType,
  var x: Float,
  var y: Float,
  val baseY: Float,
  val radius: Float,
  var hp: Int,
  var countdown: Float = 3.0f,
  var countdownActive: Boolean = false,
  var lastTickAnnounced: Int = 4,
  val wavePhase: Float = 0f,
  val waveAmp: Float = 24f
)

data class ObstacleEntity(
  val id: Long,
  val kind: ObstacleKind,
  var x: Float,
  var y: Float,
  val width: Float,
  val height: Float,
  var angleDeg: Float = 0f,
  val verticalSpeed: Float = 0f,
  val minY: Float = 120f,
  val maxY: Float = 880f,
  var dir: Float = 1f
)

data class BulletEntity(
  val id: Long,
  var x: Float,
  var y: Float,
  val vx: Float,
  val vy: Float,
  val radius: Float,
  val color: Color,
  val piercing: Boolean = false
)

data class CloneEntity(
  val id: Long,
  var x: Float,
  var y: Float,
  val offsetX: Float,
  val offsetY: Float,
  var remainingSec: Float
)

data class ParticleEntity(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  var radius: Float,
  var life: Float,
  val maxLife: Float,
  val color: Color
)

data class ShockwaveEntity(
  val x: Float,
  val y: Float,
  var radius: Float,
  val maxRadius: Float,
  var life: Float,
  val maxLife: Float,
  val color: Color
)

data class FloatingTextEntity(
  val text: String,
  var x: Float,
  var y: Float,
  var life: Float,
  val maxLife: Float,
  val color: Color
)

data class GameSnapshot(
  val level: LevelSpec,
  val status: GameStatus,
  val playerX: Float,
  val playerY: Float,
  val playerVy: Float,
  val playerRadius: Float,
  val sizeMultiplier: Float,
  val sizeTimer: Float,
  val hearts: Float,
  val maxHearts: Float,
  val lives: Int,
  val score: Long,
  val coins: Long,
  val greenCollected: Int,
  val weaponTier: Int,
  val nextUpgradeTarget: Int,
  val distanceProgress: Float,
  val worldWidth: Float,
  val scrollOffset: Float,
  val boostFlash: Float,
  val screenShake: Float,
  val respawnShieldTimer: Float,
  val obstacleInvulnTimer: Float,
  val clones: List<CloneEntity>,
  val bubbles: List<BubbleEntity>,
  val obstacles: List<ObstacleEntity>,
  val bullets: List<BulletEntity>,
  val particles: List<ParticleEntity>,
  val shockwaves: List<ShockwaveEntity>,
  val floatingTexts: List<FloatingTextEntity>
)

class GameEngine(
  private val level: LevelSpec,
  private val soundEngine: SpookySoundEngine
) {
  companion object {
    const val WORLD_HEIGHT = 1000f
    const val CEILING_Y = 48f
    const val FLOOR_Y = 952f
    const val BASE_HERO_RADIUS = 28f
    const val MAX_HEARTS = 4.0f
    const val INITIAL_LIVES = 2

    fun upgradeThresholdFor(currentTier: Int): Int = when (currentTier) {
      1 -> 2
      2 -> 5
      3 -> 9
      4 -> 14
      else -> 14
    }

    fun computeTier(greenCount: Int): Int = when {
      greenCount >= 14 -> 5
      greenCount >= 9 -> 4
      greenCount >= 5 -> 3
      greenCount >= 2 -> 2
      else -> 1
    }
  }

  private val rng = Random(System.nanoTime())
  private var nextId = 1L

  var status: GameStatus = GameStatus.PLAYING
    private set

  private var worldWidth = 1400f
  private var playerX = 260f
  private var playerY = 500f
  private var playerVy = 0f

  private var sizeMultiplier = 1.0f
  private var sizeTimer = 0f

  private var hearts = MAX_HEARTS
  private var lives = INITIAL_LIVES
  private var respawnShieldTimer = 0f
  private var obstacleInvulnTimer = 0f

  private var score = 0L
  private var coins = 0L
  private var greenCollected = 0
  private var weaponTier = 1
  private var maxWeaponTierReached = 1

  private var distanceTraveled = 0f
  private var scrollOffset = 0f
  private var elapsedSec = 0f

  private var isTouchHeld = false
  private var boostFlash = 0f
  private var screenShake = 0f

  private var fireCooldown = 0f
  private var obstacleSpawnCooldown = 1.1f
  private var bubbleSpawnCooldown = 0.45f

  private val clones = mutableListOf<CloneEntity>()
  private val bubbles = mutableListOf<BubbleEntity>()
  private val obstacles = mutableListOf<ObstacleEntity>()
  private val bullets = mutableListOf<BulletEntity>()
  private val particles = mutableListOf<ParticleEntity>()
  private val shockwaves = mutableListOf<ShockwaveEntity>()
  private val floatingTexts = mutableListOf<FloatingTextEntity>()

  init {
    soundEngine.setLevelMood(level)
  }

  fun setViewportAspect(aspectRatio: Float) {
    worldWidth = (WORLD_HEIGHT * aspectRatio).coerceIn(680f, 2200f)
    playerX = (worldWidth * 0.21f).coerceIn(130f, 340f)
  }

  fun setTouchHeld(held: Boolean) {
    isTouchHeld = held
  }

  fun onTapBoost() {
    if (status != GameStatus.PLAYING) return
    // Each tap imparts a strong upward booster impulse so tapping cadence controls flight height
    playerVy = (playerVy - 410f).coerceIn(-780f, -260f)
    boostFlash = 1.0f
    soundEngine.playJetpackBoost()
    spawnJetpackParticles(playerX - 24f * sizeMultiplier, playerY + 12f * sizeMultiplier, count = 8)
    clones.forEach { clone ->
      spawnJetpackParticles(clone.x - 18f, clone.y + 8f, count = 3)
    }
  }

  fun pause() {
    if (status == GameStatus.PLAYING) {
      status = GameStatus.PAUSED
      isTouchHeld = false
    }
  }

  fun resume() {
    if (status == GameStatus.PAUSED) {
      status = GameStatus.PLAYING
    }
  }

  fun getMaxWeaponTierReached(): Int = maxWeaponTierReached

  fun computeStars(): Int {
    if (status != GameStatus.LEVEL_COMPLETE) return 0
    return when {
      lives == 2 && hearts >= 3.0f -> 3
      lives == 2 || hearts >= 2.0f -> 2
      else -> 1
    }
  }

  fun update(rawDt: Float) {
    if (status != GameStatus.PLAYING) return
    val dt = rawDt.coerceIn(0.001f, 0.05f)
    elapsedSec += dt

    val scrollDx = level.scrollSpeed * dt
    distanceTraveled += scrollDx
    scrollOffset += scrollDx

    if (distanceTraveled >= level.targetDistance) {
      distanceTraveled = level.targetDistance
      status = GameStatus.LEVEL_COMPLETE
      soundEngine.playVictory()
      return
    }

    // Decay timers
    if (boostFlash > 0f) boostFlash = (boostFlash - dt * 3.8f).coerceAtLeast(0f)
    if (screenShake > 0f) screenShake = (screenShake - dt * 2.8f).coerceAtLeast(0f)
    if (respawnShieldTimer > 0f) respawnShieldTimer = (respawnShieldTimer - dt).coerceAtLeast(0f)
    if (obstacleInvulnTimer > 0f) obstacleInvulnTimer = (obstacleInvulnTimer - dt).coerceAtLeast(0f)

    if (sizeTimer > 0f) {
      sizeTimer = (sizeTimer - dt).coerceAtLeast(0f)
      if (sizeTimer <= 0f) {
        sizeMultiplier = 1.0f
      }
    }

    // Jetpack vertical physics
    val gravity = 1040f
    playerVy += gravity * dt
    if (isTouchHeld) {
      playerVy -= 1580f * dt
      boostFlash = max(boostFlash, 0.55f)
      if (rng.nextFloat() < 0.45f) {
        spawnJetpackParticles(playerX - 22f * sizeMultiplier, playerY + 10f * sizeMultiplier, count = 2)
      }
    }
    playerVy = playerVy.coerceIn(-780f, 760f)
    playerY += playerVy * dt

    val heroRadius = BASE_HERO_RADIUS * sizeMultiplier
    val minY = CEILING_Y + heroRadius
    val maxY = FLOOR_Y - heroRadius
    if (playerY < minY) {
      playerY = minY
      playerVy = 0f
    } else if (playerY > maxY) {
      playerY = maxY
      playerVy = 0f
    }

    // Update Clones (follow hero with offset & spring lag)
    val cloneIter = clones.iterator()
    while (cloneIter.hasNext()) {
      val clone = cloneIter.next()
      clone.remainingSec -= dt
      if (clone.remainingSec <= 0f) {
        spawnBurst(clone.x, clone.y, Color(0xFFFF7A18), 8)
        cloneIter.remove()
        continue
      }
      val targetX = (playerX + clone.offsetX).coerceAtLeast(64f)
      val targetY = (playerY + clone.offsetY).coerceIn(CEILING_Y + 24f, FLOOR_Y - 24f)
      clone.x += (targetX - clone.x) * min(1f, dt * 8f)
      clone.y += (targetY - clone.y) * min(1f, dt * 7f)
    }

    // Auto-fire gun (hero + clones)
    fireCooldown -= dt
    val fireInterval = when (weaponTier) {
      1 -> 0.28f
      2 -> 0.25f
      3 -> 0.22f
      4 -> 0.18f
      else -> 0.14f
    }
    if (fireCooldown <= 0f) {
      fireCooldown = fireInterval
      fireWeapon(playerX + heroRadius * 0.9f, playerY, weaponTier, sizeMultiplier)
      clones.forEach { clone ->
        fireWeapon(clone.x + 24f, clone.y, weaponTier.coerceAtMost(3), 0.9f)
      }
      soundEngine.playShoot(weaponTier)
    }

    // Spawn obstacles (world never stops)
    obstacleSpawnCooldown -= dt
    if (obstacleSpawnCooldown <= 0f) {
      obstacleSpawnCooldown = level.obstacleInterval * (0.85f + rng.nextFloat() * 0.35f)
      spawnObstacle()
    }

    // Spawn bubbles (more yellow bubbles for size-up!)
    bubbleSpawnCooldown -= dt
    if (bubbleSpawnCooldown <= 0f) {
      bubbleSpawnCooldown = level.bubbleSpawnInterval * (0.75f + rng.nextFloat() * 0.45f)
      spawnBubbleWave()
    }

    // Move bullets & check bubble hits
    updateBullets(dt)

    // Move obstacles & check hero collision
    updateObstacles(dt, scrollDx, heroRadius)

    // Move bubbles, tick Red 3-2-1 countdowns, & check hero/clone interactions
    updateBubbles(dt, scrollDx, heroRadius)

    // Update visual effects
    updateEffects(dt)
  }

  private fun fireWeapon(originX: Float, originY: Float, tier: Int, scale: Float) {
    val speed = 980f
    val bulletRadius = (6.5f * (0.8f + 0.25f * scale)).coerceIn(6f, 15f)
    val bulletColor = when (tier) {
      1 -> Color(0xFF00F0FF)
      2 -> Color(0xFF10FF88)
      3 -> Color(0xFFFFD426)
      4 -> Color(0xFFFF7A18)
      else -> Color(0xFFE879F9)
    }
    val piercing = tier >= 5
    when (tier) {
      1 -> {
        bullets.add(BulletEntity(nextId++, originX, originY, speed, 0f, bulletRadius, bulletColor, false))
      }
      2 -> {
        bullets.add(BulletEntity(nextId++, originX, originY - 10f * scale, speed, 0f, bulletRadius, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY + 10f * scale, speed, 0f, bulletRadius, bulletColor, false))
      }
      3 -> {
        bullets.add(BulletEntity(nextId++, originX, originY, speed, 0f, bulletRadius, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY - 8f, speed * 0.96f, -150f, bulletRadius, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY + 8f, speed * 0.96f, 150f, bulletRadius, bulletColor, false))
      }
      4 -> {
        bullets.add(BulletEntity(nextId++, originX, originY - 12f * scale, speed, -60f, bulletRadius * 1.1f, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY - 4f * scale, speed, 0f, bulletRadius * 1.1f, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY + 4f * scale, speed, 0f, bulletRadius * 1.1f, bulletColor, false))
        bullets.add(BulletEntity(nextId++, originX, originY + 12f * scale, speed, 60f, bulletRadius * 1.1f, bulletColor, false))
      }
      else -> {
        val angles = floatArrayOf(-210f, -95f, 0f, 95f, 210f)
        for (vy in angles) {
          bullets.add(
            BulletEntity(nextId++, originX, originY, speed * 1.08f, vy, bulletRadius * 1.18f, bulletColor, piercing)
          )
        }
      }
    }
  }

  private fun spawnObstacle() {
    val spawnX = worldWidth + 110f
    val roll = rng.nextFloat()
    val gapHeight = (WORLD_HEIGHT * level.obstacleGapRatio).coerceIn(250f, 440f)
    val gapCenter = (260f + rng.nextFloat() * 480f).coerceIn(CEILING_Y + gapHeight * 0.55f, FLOOR_Y - gapHeight * 0.55f)

    when {
      level.spinningGearsEnabled && roll < 0.30f -> {
        val gearRadius = 46f + rng.nextFloat() * 16f
        val y = (160f + rng.nextFloat() * 680f)
        val vSpeed = if (level.movingObstaclesEnabled) (90f + rng.nextFloat() * 70f) else 0f
        obstacles.add(
          ObstacleEntity(
            id = nextId++,
            kind = ObstacleKind.SPINNING_GEAR,
            x = spawnX,
            y = y,
            width = gearRadius * 2f,
            height = gearRadius * 2f,
            verticalSpeed = vSpeed,
            minY = CEILING_Y + gearRadius + 24f,
            maxY = FLOOR_Y - gearRadius - 24f
          )
        )
      }
      roll < 0.58f -> {
        // Floating haunted pillar
        val h = (180f + rng.nextFloat() * 140f)
        val y = (180f + rng.nextFloat() * 640f)
        val vSpeed = if (level.movingObstaclesEnabled && rng.nextFloat() < 0.5f) 85f else 0f
        obstacles.add(
          ObstacleEntity(
            id = nextId++,
            kind = ObstacleKind.FLOATING_PILLAR,
            x = spawnX,
            y = y,
            width = 58f,
            height = h,
            verticalSpeed = vSpeed,
            minY = CEILING_Y + h * 0.5f + 20f,
            maxY = FLOOR_Y - h * 0.5f - 20f
          )
        )
      }
      roll < 0.79f -> {
        // Top stalactite spire
        val topH = (gapCenter - gapHeight * 0.5f - CEILING_Y).coerceIn(130f, 420f)
        obstacles.add(
          ObstacleEntity(
            id = nextId++,
            kind = ObstacleKind.TOP_SPIRE,
            x = spawnX,
            y = CEILING_Y + topH * 0.5f,
            width = 66f,
            height = topH
          )
        )
      }
      else -> {
        // Bottom tombstone spire
        val bottomH = (FLOOR_Y - (gapCenter + gapHeight * 0.5f)).coerceIn(130f, 420f)
        obstacles.add(
          ObstacleEntity(
            id = nextId++,
            kind = ObstacleKind.BOTTOM_SPIRE,
            x = spawnX,
            y = FLOOR_Y - bottomH * 0.5f,
            width = 66f,
            height = bottomH
          )
        )
      }
    }
  }

  private fun spawnBubbleWave() {
    val count = if (rng.nextFloat() < 0.45f) 2 else 1
    for (i in 0 until count) {
      val type = pickBubbleType()
      val y = (140f + rng.nextFloat() * 720f)
      val x = worldWidth + 60f + i * 90f
      val radius = when (type) {
        BubbleType.RED_BOMB -> 36f
        BubbleType.ORANGE_CLONE -> 31f
        BubbleType.GREEN_MONEY -> 30f
        BubbleType.YELLOW_SIZE -> 30f
        BubbleType.BLUE_GHOST -> 28f
      }
      val hp = when (type) {
        BubbleType.RED_BOMB -> if (level.number >= 8) 3 else 2
        BubbleType.BLUE_GHOST -> if (level.number >= 10) 2 else 1
        else -> 1
      }
      bubbles.add(
        BubbleEntity(
          id = nextId++,
          type = type,
          x = x,
          y = y,
          baseY = y,
          radius = radius,
          hp = hp,
          countdown = 3.0f,
          wavePhase = rng.nextFloat() * (2f * PI.toFloat()),
          waveAmp = if (type == BubbleType.BLUE_GHOST) 36f else 18f
        )
      )
    }
  }

  private fun pickBubbleType(): BubbleType {
    // Weighted toward more Yellow bubbles as requested, balanced with Blue/Green/Red/Orange
    val r = rng.nextFloat()
    return when {
      r < 0.28f -> BubbleType.YELLOW_SIZE
      r < 0.52f -> BubbleType.BLUE_GHOST
      r < 0.72f -> BubbleType.GREEN_MONEY
      r < 0.88f -> BubbleType.RED_BOMB
      else -> BubbleType.ORANGE_CLONE
    }
  }

  private fun updateBullets(dt: Float) {
    val bIter = bullets.iterator()
    while (bIter.hasNext()) {
      val b = bIter.next()
      b.x += b.vx * dt
      b.y += b.vy * dt
      if (b.x > worldWidth + 80f || b.y < 0f || b.y > WORLD_HEIGHT) {
        bIter.remove()
        continue
      }

      var consumed = false
      val bubIter = bubbles.iterator()
      while (bubIter.hasNext()) {
        val bub = bubIter.next()
        // Only shoot hostile bubbles (Red bombs & Blue ghosts); let player fly into Green/Yellow/Orange powerups!
        if (bub.type != BubbleType.RED_BOMB && bub.type != BubbleType.BLUE_GHOST) continue
        val dist = hypot(b.x - bub.x, b.y - bub.y)
        if (dist <= b.radius + bub.radius) {
          bub.hp -= 1
          spawnBurst(b.x, b.y, b.color, 4)
          if (bub.hp <= 0) {
            val pts = if (bub.type == BubbleType.RED_BOMB) 180L else 90L
            score += pts
            val popColor = if (bub.type == BubbleType.RED_BOMB) Color(0xFFFF2E54) else Color(0xFF38BDF8)
            spawnBurst(bub.x, bub.y, popColor, 14)
            floatingTexts.add(FloatingTextEntity("+$pts", bub.x, bub.y - 16f, 0.7f, 0.7f, popColor))
            soundEngine.playBubblePop()
            bubIter.remove()
          }
          if (!b.piercing) {
            consumed = true
            break
          }
        }
      }
      if (consumed) {
        bIter.remove()
      }
    }
  }

  private fun updateObstacles(dt: Float, scrollDx: Float, heroRadius: Float) {
    val iter = obstacles.iterator()
    while (iter.hasNext()) {
      val obs = iter.next()
      obs.x -= scrollDx
      if (obs.kind == ObstacleKind.SPINNING_GEAR) {
        obs.angleDeg = (obs.angleDeg + 170f * dt) % 360f
      }
      if (obs.verticalSpeed > 0f) {
        obs.y += obs.verticalSpeed * obs.dir * dt
        if (obs.y < obs.minY) {
          obs.y = obs.minY
          obs.dir = 1f
        } else if (obs.y > obs.maxY) {
          obs.y = obs.maxY
          obs.dir = -1f
        }
      }
      if (obs.x < -140f) {
        iter.remove()
        continue
      }

      // Circle vs AABB (or circle vs gear) collision with hero
      if (respawnShieldTimer <= 0f && obstacleInvulnTimer <= 0f) {
        val hit = if (obs.kind == ObstacleKind.SPINNING_GEAR) {
          hypot(playerX - obs.x, playerY - obs.y) < (heroRadius * 0.85f + obs.width * 0.44f)
        } else {
          circleIntersectsRect(
            cx = playerX,
            cy = playerY,
            cr = heroRadius * 0.82f,
            rx = obs.x - obs.width * 0.5f,
            ry = obs.y - obs.height * 0.5f,
            rw = obs.width,
            rh = obs.height
          )
        }
        if (hit) {
          obstacleInvulnTimer = 0.85f
          applyDamage(1.0f, "-25% OBSTACLE", Color(0xFFFF7A18))
        }
      }
    }
  }

  private fun updateBubbles(dt: Float, scrollDx: Float, heroRadius: Float) {
    val iter = bubbles.iterator()
    while (iter.hasNext()) {
      val bub = iter.next()
      // Red countdown bombs slow down slightly once active so player clearly sees the 3-2-1 countdown
      val speedMult = if (bub.type == BubbleType.RED_BOMB && bub.countdownActive) 0.55f else 0.88f
      bub.x -= scrollDx * speedMult
      bub.y = (bub.baseY + sin(elapsedSec * 2.6f + bub.wavePhase) * bub.waveAmp)
        .coerceIn(CEILING_Y + bub.radius + 10f, FLOOR_Y - bub.radius - 10f)

      if (bub.x < -100f) {
        iter.remove()
        continue
      }

      // Red bubble 3-second countdown bomb
      if (bub.type == BubbleType.RED_BOMB) {
        if (!bub.countdownActive && bub.x < worldWidth - 30f) {
          bub.countdownActive = true
        }
        if (bub.countdownActive) {
          bub.countdown -= dt
          val ceilSec = kotlin.math.ceil(bub.countdown.toDouble()).toInt().coerceIn(0, 3)
          if (ceilSec in 1..3 && ceilSec < bub.lastTickAnnounced) {
            bub.lastTickAnnounced = ceilSec
            soundEngine.playCountdownTick(ceilSec)
          }
          if (bub.countdown <= 0f) {
            triggerRedBlast(bub.x, bub.y)
            iter.remove()
            continue
          }
        }
      }

      // Check hero collision
      val heroHit = hypot(playerX - bub.x, playerY - bub.y) <= heroRadius + bub.radius
      val cloneHit = if (!heroHit && (bub.type == BubbleType.GREEN_MONEY || bub.type == BubbleType.YELLOW_SIZE || bub.type == BubbleType.ORANGE_CLONE)) {
        clones.any { clone -> hypot(clone.x - bub.x, clone.y - bub.y) <= 24f + bub.radius }
      } else {
        false
      }

      if (heroHit || cloneHit) {
        when (bub.type) {
          BubbleType.GREEN_MONEY -> {
            coins += 25L
            score += 120L
            greenCollected += 1
            val newTier = computeTier(greenCollected)
            if (newTier > weaponTier) {
              weaponTier = newTier
              maxWeaponTierReached = max(maxWeaponTierReached, newTier)
              soundEngine.playWeaponUpgrade()
              shockwaves.add(ShockwaveEntity(playerX, playerY, 20f, 160f, 0.45f, 0.45f, Color(0xFF10FF88)))
              floatingTexts.add(FloatingTextEntity("GUN LV.$weaponTier!", playerX, playerY - 48f, 1.1f, 1.1f, Color(0xFF10FF88)))
            } else {
              soundEngine.playMoneyCollect()
              floatingTexts.add(FloatingTextEntity("+$25", bub.x, bub.y - 20f, 0.8f, 0.8f, Color(0xFF10FF88)))
            }
            spawnBurst(bub.x, bub.y, Color(0xFF10FF88), 14)
            iter.remove()
          }
          BubbleType.YELLOW_SIZE -> {
            sizeMultiplier = (sizeMultiplier + 0.18f).coerceAtMost(1.90f)
            sizeTimer = 10.0f
            score += 100L
            soundEngine.playSizeUp()
            spawnBurst(bub.x, bub.y, Color(0xFFFFD426), 14)
            floatingTexts.add(FloatingTextEntity("SIZE UP!", playerX, playerY - 44f, 0.9f, 0.9f, Color(0xFFFFD426)))
            iter.remove()
          }
          BubbleType.ORANGE_CLONE -> {
            spawnClone()
            score += 150L
            soundEngine.playCloneSpawn()
            spawnBurst(bub.x, bub.y, Color(0xFFFF7A18), 16)
            floatingTexts.add(FloatingTextEntity("CLONE x${clones.size + 1}!", playerX, playerY - 44f, 1.0f, 1.0f, Color(0xFFFF7A18)))
            iter.remove()
          }
          BubbleType.BLUE_GHOST -> {
            if (respawnShieldTimer <= 0f) {
              applyDamage(0.4f, "-10% HP", Color(0xFF38BDF8))
            }
            spawnBurst(bub.x, bub.y, Color(0xFF38BDF8), 12)
            iter.remove()
          }
          BubbleType.RED_BOMB -> {
            triggerRedBlast(bub.x, bub.y)
            iter.remove()
          }
        }
      }
    }
  }

  private fun triggerRedBlast(x: Float, y: Float) {
    soundEngine.playRedBlast()
    screenShake = 1.0f
    shockwaves.add(ShockwaveEntity(x, y, 25f, 240f, 0.45f, 0.45f, Color(0xFFFF2E54)))
    spawnBurst(x, y, Color(0xFFFF2E54), 24)
    if (respawnShieldTimer <= 0f) {
      applyDamage(2.0f, "-50% BLAST!", Color(0xFFFF2E54))
    }
  }

  private fun applyDamage(heartLoss: Float, label: String, color: Color) {
    hearts -= heartLoss
    screenShake = max(screenShake, 0.7f)
    soundEngine.playHurt()
    floatingTexts.add(FloatingTextEntity(label, playerX, playerY - 42f, 0.95f, 0.95f, color))
    spawnBurst(playerX, playerY, color, 12)

    if (hearts <= 0.001f) {
      lives -= 1
      if (lives > 0) {
        hearts = MAX_HEARTS
        respawnShieldTimer = 2.0f
        shockwaves.add(ShockwaveEntity(playerX, playerY, 20f, 190f, 0.55f, 0.55f, Color(0xFF00F0FF)))
        floatingTexts.add(FloatingTextEntity("-1 LIFE! SHIELD", playerX, playerY - 72f, 1.2f, 1.2f, Color(0xFF00F0FF)))
      } else {
        hearts = 0f
        status = GameStatus.GAME_OVER
        isTouchHeld = false
        soundEngine.playGameOver()
      }
    }
  }

  private fun spawnClone() {
    val offsets = listOf(
      Pair(-72f, -68f),
      Pair(-72f, 68f),
      Pair(-124f, -34f),
      Pair(-124f, 34f)
    )
    if (clones.size < 4) {
      val idx = clones.size
      val (ox, oy) = offsets[idx]
      clones.add(
        CloneEntity(
          id = nextId++,
          x = (playerX + ox).coerceAtLeast(50f),
          y = (playerY + oy).coerceIn(CEILING_Y + 24f, FLOOR_Y - 24f),
          offsetX = ox,
          offsetY = oy,
          remainingSec = 14.0f
        )
      )
    } else {
      // Refresh all clone timers
      clones.forEach { it.remainingSec = 14.0f }
    }
  }

  private fun spawnJetpackParticles(x: Float, y: Float, count: Int) {
    repeat(count) {
      val flameColor = if (rng.nextFloat() < 0.5f) Color(0xFFFF7A18) else Color(0xFFFFD426)
      particles.add(
        ParticleEntity(
          x = x + (rng.nextFloat() - 0.5f) * 10f,
          y = y + (rng.nextFloat() - 0.5f) * 10f,
          vx = -180f - rng.nextFloat() * 140f,
          vy = 90f + rng.nextFloat() * 160f,
          radius = 4f + rng.nextFloat() * 5f,
          life = 0.28f + rng.nextFloat() * 0.16f,
          maxLife = 0.44f,
          color = flameColor
        )
      )
    }
  }

  private fun spawnBurst(x: Float, y: Float, color: Color, count: Int) {
    repeat(count) {
      val angle = rng.nextFloat() * (2f * PI.toFloat())
      val speed = 80f + rng.nextFloat() * 240f
      particles.add(
        ParticleEntity(
          x = x,
          y = y,
          vx = cos(angle) * speed,
          vy = sin(angle) * speed,
          radius = 3.5f + rng.nextFloat() * 5.5f,
          life = 0.42f,
          maxLife = 0.42f,
          color = color
        )
      )
    }
  }

  private fun updateEffects(dt: Float) {
    val pIter = particles.iterator()
    while (pIter.hasNext()) {
      val p = pIter.next()
      p.life -= dt
      if (p.life <= 0f) {
        pIter.remove()
      } else {
        p.x += p.vx * dt
        p.y += p.vy * dt
      }
    }

    val sIter = shockwaves.iterator()
    while (sIter.hasNext()) {
      val s = sIter.next()
      s.life -= dt
      if (s.life <= 0f) {
        sIter.remove()
      } else {
        val prog = 1f - (s.life / s.maxLife)
        s.radius = s.maxRadius * prog
      }
    }

    val fIter = floatingTexts.iterator()
    while (fIter.hasNext()) {
      val f = fIter.next()
      f.life -= dt
      if (f.life <= 0f) {
        fIter.remove()
      } else {
        f.y -= 55f * dt
      }
    }
  }

  private fun circleIntersectsRect(
    cx: Float,
    cy: Float,
    cr: Float,
    rx: Float,
    ry: Float,
    rw: Float,
    rh: Float
  ): Boolean {
    val closestX = cx.coerceIn(rx, rx + rw)
    val closestY = cy.coerceIn(ry, ry + rh)
    val dx = cx - closestX
    val dy = cy - closestY
    return (dx * dx + dy * dy) <= (cr * cr)
  }

  fun snapshot(): GameSnapshot = GameSnapshot(
    level = level,
    status = status,
    playerX = playerX,
    playerY = playerY,
    playerVy = playerVy,
    playerRadius = BASE_HERO_RADIUS * sizeMultiplier,
    sizeMultiplier = sizeMultiplier,
    sizeTimer = sizeTimer,
    hearts = hearts,
    maxHearts = MAX_HEARTS,
    lives = lives,
    score = score,
    coins = coins,
    greenCollected = greenCollected,
    weaponTier = weaponTier,
    nextUpgradeTarget = upgradeThresholdFor(weaponTier),
    distanceProgress = (distanceTraveled / level.targetDistance).coerceIn(0f, 1f),
    worldWidth = worldWidth,
    scrollOffset = scrollOffset,
    boostFlash = boostFlash,
    screenShake = screenShake,
    respawnShieldTimer = respawnShieldTimer,
    obstacleInvulnTimer = obstacleInvulnTimer,
    clones = clones.map { it.copy() },
    bubbles = bubbles.map { it.copy() },
    obstacles = obstacles.map { it.copy() },
    bullets = bullets.map { it.copy() },
    particles = particles.map { it.copy() },
    shockwaves = shockwaves.map { it.copy() },
    floatingTexts = floatingTexts.map { it.copy() }
  )
}
