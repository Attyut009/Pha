package com.example.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.game.BiomeStyle
import com.example.game.BubbleEntity
import com.example.game.BubbleType
import com.example.game.GameEngine
import com.example.game.GameSnapshot
import com.example.game.LevelSpec
import com.example.game.ObstacleEntity
import com.example.game.ObstacleKind
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GameCanvasRenderer(
  snapshot: GameSnapshot,
  modifier: Modifier = Modifier
) {
  val labelPaint = remember {
    Paint().apply {
      isAntiAlias = true
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    val scaleY = size.height / GameEngine.WORLD_HEIGHT
    val scaleX = size.width / snapshot.worldWidth

    val shakeX = if (snapshot.screenShake > 0f) {
      sin(snapshot.scrollOffset * 0.4f) * snapshot.screenShake * 10f
    } else 0f
    val shakeY = if (snapshot.screenShake > 0f) {
      cos(snapshot.scrollOffset * 0.55f) * snapshot.screenShake * 10f
    } else 0f

    // 1. Spooky Sky & Parallax Silhouettes
    drawSpookyBackground(
      level = snapshot.level,
      scrollOffset = snapshot.scrollOffset,
      w = size.width,
      h = size.height
    )

    // 2. Ceiling & Floor Haunted Rails
    val ceilingH = GameEngine.CEILING_Y * scaleY
    val floorY = GameEngine.FLOOR_Y * scaleY
    drawRect(
      brush = Brush.verticalGradient(
        listOf(Color.Black.copy(alpha = 0.85f), snapshot.level.silhouetteNear)
      ),
      topLeft = Offset(0f, 0f),
      size = Size(size.width, ceilingH)
    )
    drawLine(
      color = snapshot.level.accentColor.copy(alpha = 0.55f),
      start = Offset(0f, ceilingH),
      end = Offset(size.width, ceilingH),
      strokeWidth = 3f
    )
    drawRect(
      brush = Brush.verticalGradient(
        listOf(snapshot.level.silhouetteNear, Color.Black.copy(alpha = 0.9f))
      ),
      topLeft = Offset(0f, floorY),
      size = Size(size.width, size.height - floorY)
    )
    drawLine(
      color = snapshot.level.accentColor.copy(alpha = 0.65f),
      start = Offset(0f, floorY),
      end = Offset(size.width, floorY),
      strokeWidth = 3.5f
    )

    // 3. Obstacles
    for (obs in snapshot.obstacles) {
      drawObstacle(obs, snapshot.level, scaleX, scaleY, shakeX, shakeY)
    }

    // 4. Bullets
    for (b in snapshot.bullets) {
      val bx = b.x * scaleX + shakeX
      val by = b.y * scaleY + shakeY
      val br = b.radius * scaleY
      drawCircle(
        color = b.color.copy(alpha = 0.32f),
        radius = br * 2.1f,
        center = Offset(bx, by)
      )
      drawOval(
        color = b.color,
        topLeft = Offset(bx - br * 1.6f, by - br * 0.85f),
        size = Size(br * 3.2f, br * 1.7f)
      )
      drawCircle(
        color = Color.White,
        radius = br * 0.55f,
        center = Offset(bx + br * 0.4f, by)
      )
    }

    // 5. Bubbles
    for (bub in snapshot.bubbles) {
      drawBubble(bub, scaleX, scaleY, shakeX, shakeY, labelPaint)
    }

    // 6. Clones
    for (clone in snapshot.clones) {
      drawJetpackPilot(
        cx = clone.x * scaleX + shakeX,
        cy = clone.y * scaleY + shakeY,
        radius = GameEngine.BASE_HERO_RADIUS * 0.85f * scaleY,
        vy = snapshot.playerVy,
        boostFlash = snapshot.boostFlash,
        primaryColor = Color(0xFFFF7A18),
        visorColor = Color(0xFFFFD426),
        isClone = true,
        shieldActive = false,
        alpha = if (clone.remainingSec < 2.5f && ((clone.remainingSec * 8f).toInt() % 2 == 0)) 0.45f else 0.88f
      )
    }

    // 7. Main Jetpack Hero
    val heroAlpha = if (
      (snapshot.respawnShieldTimer > 0f || snapshot.obstacleInvulnTimer > 0f) &&
      ((snapshot.scrollOffset * 0.08f).toInt() % 2 == 0)
    ) 0.48f else 1.0f

    drawJetpackPilot(
      cx = snapshot.playerX * scaleX + shakeX,
      cy = snapshot.playerY * scaleY + shakeY,
      radius = snapshot.playerRadius * scaleY,
      vy = snapshot.playerVy,
      boostFlash = snapshot.boostFlash,
      primaryColor = snapshot.level.accentColor,
      visorColor = if (snapshot.sizeTimer > 0f) Color(0xFFFFD426) else Color(0xFF00F0FF),
      isClone = false,
      shieldActive = snapshot.respawnShieldTimer > 0f,
      alpha = heroAlpha
    )

    // 8. Shockwaves
    for (sw in snapshot.shockwaves) {
      val progress = 1f - (sw.life / sw.maxLife)
      drawCircle(
        color = sw.color.copy(alpha = (1f - progress).coerceIn(0f, 1f) * 0.85f),
        radius = sw.radius * scaleY,
        center = Offset(sw.x * scaleX + shakeX, sw.y * scaleY + shakeY),
        style = Stroke(width = (8f * (1f - progress) + 2f) * scaleY)
      )
    }

    // 9. Particles
    for (p in snapshot.particles) {
      val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
      drawCircle(
        color = p.color.copy(alpha = alpha),
        radius = p.radius * scaleY,
        center = Offset(p.x * scaleX + shakeX, p.y * scaleY + shakeY)
      )
    }

    // 10. Floating Callout Texts
    for (ft in snapshot.floatingTexts) {
      val alpha = ((ft.life / ft.maxLife) * 255).toInt().coerceIn(0, 255)
      labelPaint.color = ft.color.copy(alpha = alpha / 255f).toArgb()
      labelPaint.textSize = (24f * scaleY).coerceIn(22f, 44f)
      drawContext.canvas.nativeCanvas.drawText(
        ft.text,
        ft.x * scaleX + shakeX,
        ft.y * scaleY + shakeY,
        labelPaint
      )
    }
  }
}

private fun DrawScope.drawSpookyBackground(
  level: LevelSpec,
  scrollOffset: Float,
  w: Float,
  h: Float
) {
  drawRect(
    brush = Brush.verticalGradient(listOf(level.skyTop, level.skyBottom)),
    size = Size(w, h)
  )

  // Moon or Eclipse
  val moonCenter = Offset(w * 0.78f, h * 0.22f)
  val moonRadius = h * 0.095f
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(level.fogColor.copy(alpha = 0.35f), Color.Transparent),
      center = moonCenter,
      radius = moonRadius * 2.5f
    ),
    radius = moonRadius * 2.5f,
    center = moonCenter
  )
  drawCircle(
    color = level.moonColor,
    radius = moonRadius,
    center = moonCenter
  )
  if (level.biomeStyle == BiomeStyle.ECLIPSE || level.biomeStyle == BiomeStyle.VOID) {
    drawCircle(
      color = Color(0xFFFF2E54),
      radius = moonRadius * 1.05f,
      center = moonCenter,
      style = Stroke(width = 6f)
    )
  }

  // Drifting spooky stars
  for (i in 0 until 24) {
    val sx = ((i * 197f - scrollOffset * 0.08f) % w + w) % w
    val sy = ((i * 89f) % (h * 0.6f)) + h * 0.06f
    drawCircle(
      color = Color.White.copy(alpha = if (i % 3 == 0) 0.65f else 0.3f),
      radius = if (i % 4 == 0) 2.8f else 1.6f,
      center = Offset(sx, sy)
    )
  }

  // Far parallax spooky silhouettes
  val farStep = w * 0.24f
  val farShift = (scrollOffset * 0.22f) % farStep
  for (i in -1..6) {
    val x = i * farStep - farShift
    val towerH = h * (0.22f + ((i + 3) % 3) * 0.08f)
    when (level.biomeStyle) {
      BiomeStyle.GRAVEYARD, BiomeStyle.MARSH, BiomeStyle.FOREST -> {
        // Tombstone / dead tree spire
        drawRect(
          color = level.silhouetteFar,
          topLeft = Offset(x + farStep * 0.2f, h - towerH),
          size = Size(farStep * 0.22f, towerH)
        )
        drawCircle(
          color = level.silhouetteFar,
          radius = farStep * 0.11f,
          center = Offset(x + farStep * 0.31f, h - towerH)
        )
      }
      BiomeStyle.CLOCKWORK, BiomeStyle.LAB -> {
        drawCircle(
          color = level.silhouetteFar,
          radius = farStep * 0.24f,
          center = Offset(x + farStep * 0.4f, h - towerH * 0.7f),
          style = Stroke(width = 16f)
        )
        drawRect(
          color = level.silhouetteFar,
          topLeft = Offset(x + farStep * 0.28f, h - towerH),
          size = Size(farStep * 0.24f, towerH)
        )
      }
      else -> {
        // Haunted gothic castle / cavern spire
        val path = Path().apply {
          moveTo(x, h)
          lineTo(x + farStep * 0.25f, h - towerH)
          lineTo(x + farStep * 0.48f, h - towerH * 0.65f)
          lineTo(x + farStep * 0.72f, h - towerH * 1.1f)
          lineTo(x + farStep, h)
          close()
        }
        drawPath(path, level.silhouetteFar)
      }
    }
  }

  // Near ground mist & silhouettes
  val nearStep = w * 0.32f
  val nearShift = (scrollOffset * 0.48f) % nearStep
  for (i in -1..5) {
    val x = i * nearStep - nearShift
    drawOval(
      color = level.fogColor.copy(alpha = 0.12f),
      topLeft = Offset(x, h * 0.76f),
      size = Size(nearStep * 1.15f, h * 0.24f)
    )
  }
}

private fun DrawScope.drawObstacle(
  obs: ObstacleEntity,
  level: LevelSpec,
  scaleX: Float,
  scaleY: Float,
  shakeX: Float,
  shakeY: Float
) {
  val cx = obs.x * scaleX + shakeX
  val cy = obs.y * scaleY + shakeY
  val w = obs.width * scaleX
  val h = obs.height * scaleY

  when (obs.kind) {
    ObstacleKind.SPINNING_GEAR -> {
      val radius = (obs.width * 0.5f) * scaleY
      rotate(degrees = obs.angleDeg, pivot = Offset(cx, cy)) {
        for (tooth in 0 until 8) {
          rotate(degrees = tooth * 45f, pivot = Offset(cx, cy)) {
            drawRoundRect(
              color = level.accentColor.copy(alpha = 0.85f),
              topLeft = Offset(cx - radius * 0.18f, cy - radius * 1.06f),
              size = Size(radius * 0.36f, radius * 0.38f),
              cornerRadius = CornerRadius(4f, 4f)
            )
          }
        }
        drawCircle(
          color = Color(0xFF1F1638),
          radius = radius * 0.82f,
          center = Offset(cx, cy)
        )
        drawCircle(
          color = level.accentColor,
          radius = radius * 0.82f,
          center = Offset(cx, cy),
          style = Stroke(width = 4f)
        )
        drawCircle(
          color = Color(0xFFFF2E54),
          radius = radius * 0.24f,
          center = Offset(cx, cy)
        )
      }
    }
    ObstacleKind.TOP_SPIRE -> {
      val path = Path().apply {
        moveTo(cx - w * 0.5f, cy - h * 0.5f)
        lineTo(cx + w * 0.5f, cy - h * 0.5f)
        lineTo(cx + w * 0.14f, cy + h * 0.5f)
        lineTo(cx - w * 0.14f, cy + h * 0.5f)
        close()
      }
      drawPath(path, Color(0xFF1E143B))
      drawPath(path, level.accentColor.copy(alpha = 0.75f), style = Stroke(width = 3f))
    }
    ObstacleKind.BOTTOM_SPIRE -> {
      val path = Path().apply {
        moveTo(cx - w * 0.16f, cy - h * 0.5f)
        lineTo(cx + w * 0.16f, cy - h * 0.5f)
        lineTo(cx + w * 0.5f, cy + h * 0.5f)
        lineTo(cx - w * 0.5f, cy + h * 0.5f)
        close()
      }
      drawPath(path, Color(0xFF1E143B))
      drawPath(path, level.accentColor.copy(alpha = 0.75f), style = Stroke(width = 3f))
    }
    ObstacleKind.FLOATING_PILLAR -> {
      drawRoundRect(
        color = Color(0xFF1B1136),
        topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f),
        size = Size(w, h),
        cornerRadius = CornerRadius(14f, 14f)
      )
      drawRoundRect(
        color = level.accentColor.copy(alpha = 0.85f),
        topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f),
        size = Size(w, h),
        cornerRadius = CornerRadius(14f, 14f),
        style = Stroke(width = 3.5f)
      )
      // Glowing hazard rune strip
      drawLine(
        color = Color(0xFFFF7A18).copy(alpha = 0.8f),
        start = Offset(cx, cy - h * 0.32f),
        end = Offset(cx, cy + h * 0.32f),
        strokeWidth = 4f
      )
    }
  }
}

private fun DrawScope.drawBubble(
  bub: BubbleEntity,
  scaleX: Float,
  scaleY: Float,
  shakeX: Float,
  shakeY: Float,
  labelPaint: Paint
) {
  val cx = bub.x * scaleX + shakeX
  val cy = bub.y * scaleY + shakeY
  val r = bub.radius * scaleY

  val mainColor = when (bub.type) {
    BubbleType.GREEN_MONEY -> Color(0xFF10FF88)
    BubbleType.RED_BOMB -> Color(0xFFFF2E54)
    BubbleType.BLUE_GHOST -> Color(0xFF38BDF8)
    BubbleType.YELLOW_SIZE -> Color(0xFFFFD426)
    BubbleType.ORANGE_CLONE -> Color(0xFFFF7A18)
  }

  // Outer aura
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(mainColor.copy(alpha = 0.42f), Color.Transparent),
      center = Offset(cx, cy),
      radius = r * 1.55f
    ),
    radius = r * 1.55f,
    center = Offset(cx, cy)
  )

  // Translucent bubble sphere
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(mainColor.copy(alpha = 0.28f), mainColor.copy(alpha = 0.72f)),
      center = Offset(cx - r * 0.25f, cy - r * 0.25f),
      radius = r * 1.1f
    ),
    radius = r,
    center = Offset(cx, cy)
  )
  drawCircle(
    color = mainColor,
    radius = r,
    center = Offset(cx, cy),
    style = Stroke(width = 3.2f)
  )

  // Specular highlight
  drawCircle(
    color = Color.White.copy(alpha = 0.7f),
    radius = r * 0.22f,
    center = Offset(cx - r * 0.38f, cy - r * 0.38f)
  )

  // Distinct emblem inside bubble
  when (bub.type) {
    BubbleType.GREEN_MONEY -> {
      labelPaint.color = Color.White.toArgb()
      labelPaint.textSize = (r * 1.05f).coerceAtLeast(22f)
      drawContext.canvas.nativeCanvas.drawText("$", cx, cy + r * 0.36f, labelPaint)
    }
    BubbleType.RED_BOMB -> {
      val countInt = ceil(bub.countdown.toDouble()).toInt().coerceIn(1, 3)
      val sweep = (bub.countdown / 3.0f).coerceIn(0f, 1f) * 360f
      drawArc(
        color = Color.White,
        startAngle = -90f,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = Offset(cx - r * 1.18f, cy - r * 1.18f),
        size = Size(r * 2.36f, r * 2.36f),
        style = Stroke(width = 4.5f)
      )
      labelPaint.color = Color.White.toArgb()
      labelPaint.textSize = (r * 1.1f).coerceAtLeast(24f)
      drawContext.canvas.nativeCanvas.drawText(countInt.toString(), cx, cy + r * 0.38f, labelPaint)
    }
    BubbleType.BLUE_GHOST -> {
      // Spooky glowing ghost eyes
      drawCircle(Color.White, r * 0.16f, Offset(cx - r * 0.26f, cy - r * 0.08f))
      drawCircle(Color.White, r * 0.16f, Offset(cx + r * 0.26f, cy - r * 0.08f))
      drawArc(
        color = Color.White,
        startAngle = 15f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(cx - r * 0.28f, cy + r * 0.08f),
        size = Size(r * 0.56f, r * 0.32f),
        style = Stroke(width = 3f)
      )
    }
    BubbleType.YELLOW_SIZE -> {
      labelPaint.color = Color(0xFF1A1000).toArgb()
      labelPaint.textSize = (r * 0.72f).coerceAtLeast(18f)
      drawContext.canvas.nativeCanvas.drawText("SIZE+", cx, cy + r * 0.26f, labelPaint)
    }
    BubbleType.ORANGE_CLONE -> {
      labelPaint.color = Color.White.toArgb()
      labelPaint.textSize = (r * 0.85f).coerceAtLeast(20f)
      drawContext.canvas.nativeCanvas.drawText("x2", cx, cy + r * 0.3f, labelPaint)
    }
  }
}

private fun DrawScope.drawJetpackPilot(
  cx: Float,
  cy: Float,
  radius: Float,
  vy: Float,
  boostFlash: Float,
  primaryColor: Color,
  visorColor: Color,
  isClone: Boolean,
  shieldActive: Boolean,
  alpha: Float
) {
  val tiltDeg = (vy * 0.032f).coerceIn(-22f, 22f)

  if (shieldActive) {
    drawCircle(
      color = Color(0xFF00F0FF).copy(alpha = 0.28f),
      radius = radius * 1.48f,
      center = Offset(cx, cy)
    )
    drawCircle(
      color = Color(0xFF00F0FF),
      radius = radius * 1.48f,
      center = Offset(cx, cy),
      style = Stroke(width = 3f)
    )
  }

  rotate(degrees = tiltDeg, pivot = Offset(cx, cy)) {
    // Jetpack Thruster Pack (left of hero)
    drawRoundRect(
      color = Color(0xFF312457).copy(alpha = alpha),
      topLeft = Offset(cx - radius * 0.98f, cy - radius * 0.52f),
      size = Size(radius * 0.48f, radius * 1.04f),
      cornerRadius = CornerRadius(radius * 0.2f, radius * 0.2f)
    )

    // Jetpack Flame Cone
    val flameScale = 0.75f + boostFlash * 0.9f
    val flamePath = Path().apply {
      moveTo(cx - radius * 0.92f, cy + radius * 0.45f)
      lineTo(cx - radius * 0.56f, cy + radius * 0.45f)
      lineTo(cx - radius * 0.82f, cy + radius * (0.6f + 0.95f * flameScale))
      close()
    }
    drawPath(flamePath, Color(0xFFFF7A18).copy(alpha = alpha))

    // Hero Body Suit
    drawRoundRect(
      color = Color(0xFF191233).copy(alpha = alpha),
      topLeft = Offset(cx - radius * 0.55f, cy - radius * 0.35f),
      size = Size(radius * 1.05f, radius * 1.1f),
      cornerRadius = CornerRadius(radius * 0.35f, radius * 0.35f)
    )
    drawRoundRect(
      color = primaryColor.copy(alpha = alpha),
      topLeft = Offset(cx - radius * 0.55f, cy - radius * 0.35f),
      size = Size(radius * 1.05f, radius * 1.1f),
      cornerRadius = CornerRadius(radius * 0.35f, radius * 0.35f),
      style = Stroke(width = 3f)
    )

    // Helmet & Glowing Visor
    drawCircle(
      color = Color(0xFF231947).copy(alpha = alpha),
      radius = radius * 0.58f,
      center = Offset(cx + radius * 0.05f, cy - radius * 0.42f)
    )
    drawCircle(
      color = primaryColor.copy(alpha = alpha),
      radius = radius * 0.58f,
      center = Offset(cx + radius * 0.05f, cy - radius * 0.42f),
      style = Stroke(width = 3f)
    )
    drawOval(
      color = visorColor.copy(alpha = alpha),
      topLeft = Offset(cx - radius * 0.06f, cy - radius * 0.65f),
      size = Size(radius * 0.62f, radius * 0.42f)
    )

    // Blaster Gun Barrel pointing right
    drawRoundRect(
      color = (if (isClone) Color(0xFFFF7A18) else Color(0xFFE2E8F0)).copy(alpha = alpha),
      topLeft = Offset(cx + radius * 0.35f, cy - radius * 0.06f),
      size = Size(radius * 0.78f, radius * 0.28f),
      cornerRadius = CornerRadius(6f, 6f)
    )
    drawCircle(
      color = visorColor.copy(alpha = alpha),
      radius = radius * 0.12f,
      center = Offset(cx + radius * 1.12f, cy + radius * 0.08f)
    )
  }
}
