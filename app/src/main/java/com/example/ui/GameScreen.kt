package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.game.GameEngine
import com.example.game.GameStatus
import com.example.game.LevelCatalog
import com.example.game.SpookySoundEngine
import com.example.ui.theme.CrimsonBlast
import com.example.ui.theme.CryptSurface
import com.example.ui.theme.CryptSurfaceElevated
import com.example.ui.theme.EctoplasmGreen
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.HauntedOutline
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpectralCyan
import com.example.ui.theme.VoidMidnight
import kotlinx.coroutines.isActive

@Composable
fun GameScreen(
  levelNumber: Int,
  soundEnabled: Boolean,
  onToggleSound: () -> Unit,
  onSaveOutcome: (levelNumber: Int, score: Long, coins: Long, stars: Int, completed: Boolean, maxWeaponTier: Int) -> Unit,
  onSelectLevel: (Int) -> Unit,
  onExitToCampaign: () -> Unit
) {
  val soundEngine = remember { SpookySoundEngine() }
  var attemptKey by remember(levelNumber) { mutableIntStateOf(0) }
  val levelSpec = remember(levelNumber) { LevelCatalog.forLevel(levelNumber) }
  val engine = remember(levelNumber, attemptKey) { GameEngine(levelSpec, soundEngine) }

  var snapshot by remember(engine) { mutableStateOf(engine.snapshot()) }
  var outcomeRecorded by remember(engine) { mutableStateOf(false) }

  DisposableEffect(soundEngine) {
    soundEngine.start()
    onDispose {
      soundEngine.isMusicActive = false
      soundEngine.stop()
    }
  }

  LaunchedEffect(soundEnabled, snapshot.status) {
    soundEngine.isMuted = !soundEnabled
    soundEngine.isMusicActive = snapshot.status == GameStatus.PLAYING
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, engine) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE) {
        engine.pause()
        soundEngine.isMusicActive = false
        snapshot = engine.snapshot()
      } else if (event == Lifecycle.Event.ON_RESUME) {
        soundEngine.isMusicActive = engine.status == GameStatus.PLAYING
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Save outcome once when level finishes or ends
  LaunchedEffect(snapshot.status) {
    if (!outcomeRecorded && (snapshot.status == GameStatus.LEVEL_COMPLETE || snapshot.status == GameStatus.GAME_OVER)) {
      outcomeRecorded = true
      onSaveOutcome(
        levelSpec.number,
        snapshot.score,
        snapshot.coins,
        engine.computeStars(),
        snapshot.status == GameStatus.LEVEL_COMPLETE,
        engine.getMaxWeaponTierReached()
      )
    }
  }

  BackHandler {
    if (engine.status == GameStatus.PLAYING) {
      engine.pause()
      snapshot = engine.snapshot()
    } else {
      onExitToCampaign()
    }
  }

  LaunchedEffect(engine) {
    var lastNanos = 0L
    while (isActive) {
      withFrameNanos { frameNanos ->
        if (lastNanos != 0L) {
          val dt = (frameNanos - lastNanos) / 1_000_000_000f
          engine.update(dt)
          snapshot = engine.snapshot()
        }
        lastNanos = frameNanos
      }
    }
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(VoidMidnight)
  ) {
    val aspect = if (maxHeight > 0.dp) (maxWidth / maxHeight) else 1.5f
    LaunchedEffect(aspect) {
      engine.setViewportAspect(aspect)
    }

    // Touch-anywhere gameplay canvas
    Box(
      modifier = Modifier
        .fillMaxSize()
        .pointerInput(engine) {
          awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            engine.onTapBoost()
            engine.setTouchHeld(true)
            waitForUpOrCancellation()
            engine.setTouchHeld(false)
          }
        }
        .testTag("game_play_area")
    ) {
      GameCanvasRenderer(snapshot = snapshot)
    }

    // Top HUD Overlay
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        // 4 Hearts + 2 Lives badge
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = VoidMidnight.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, HauntedOutline.copy(alpha = 0.8f))
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
              for (i in 0 until 4) {
                val fill = (snapshot.hearts - i).coerceIn(0f, 1f)
                FractionalHeartIcon(fill = fill)
              }
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = SpectralCyan.copy(alpha = 0.18f),
              border = BorderStroke(1.dp, SpectralCyan.copy(alpha = 0.65f))
            ) {
              Text(
                text = "LIVES ${snapshot.lives}",
                style = MaterialTheme.typography.labelMedium,
                color = SpectralCyan,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
              )
            }
          }
        }

        // Controls (Sound + Pause, full 48dp touch targets)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = VoidMidnight.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, HauntedOutline.copy(alpha = 0.8f))
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = onToggleSound,
                modifier = Modifier.testTag("hud_sound_button")
              ) {
                Icon(
                  imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                  contentDescription = stringResource(R.string.toggle_sound),
                  tint = if (soundEnabled) SpectralCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              IconButton(
                onClick = {
                  if (engine.status == GameStatus.PLAYING) {
                    engine.pause()
                    snapshot = engine.snapshot()
                  } else if (engine.status == GameStatus.PAUSED) {
                    engine.resume()
                    snapshot = engine.snapshot()
                  }
                },
                modifier = Modifier.testTag("hud_pause_button")
              ) {
                Icon(
                  imageVector = Icons.Rounded.Pause,
                  contentDescription = stringResource(R.string.pause_game),
                  tint = Color.White
                )
              }
            }
          }
        }
      }

      // Second HUD Row: Level Progress + Weapon Tier + Green Money + Score
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = VoidMidnight.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, HauntedOutline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "LV.${levelSpec.number} ${levelSpec.name}",
              style = MaterialTheme.typography.labelMedium,
              color = levelSpec.accentColor
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "GUN LV.${snapshot.weaponTier}",
                style = MaterialTheme.typography.labelMedium,
                color = EctoplasmGreen
              )
              Text(
                text = "$${snapshot.coins}",
                style = MaterialTheme.typography.labelMedium,
                color = EctoplasmGreen
              )
              Text(
                text = "PTS ${snapshot.score}",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
              )
            }
          }

          LinearProgressIndicator(
            progress = { snapshot.distanceProgress },
            color = levelSpec.accentColor,
            trackColor = CryptSurfaceElevated,
            modifier = Modifier
              .fillMaxWidth()
              .height(6.dp)
              .clip(RoundedCornerShape(3.dp))
          )
        }
      }

      // Active Powerup Pills (Size Up / Clones)
      if (snapshot.sizeTimer > 0f || snapshot.clones.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (snapshot.sizeTimer > 0f) {
            BuffPill(
              text = "GIANT ${String.format("%.1f", snapshot.sizeMultiplier)}x (${snapshot.sizeTimer.toInt()}s)",
              color = SolarAmber
            )
          }
          if (snapshot.clones.isNotEmpty()) {
            BuffPill(
              text = "CLONES x${snapshot.clones.size + 1}",
              color = EmberOrange
            )
          }
        }
      }
    }

    // Brief Tap Instruction at start of flight
    if (snapshot.distanceProgress < 0.08f && snapshot.status == GameStatus.PLAYING) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = VoidMidnight.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, SpectralCyan.copy(alpha = 0.6f)),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(bottom = 24.dp)
      ) {
        Text(
          text = "TAP ANYWHERE TO BOOST & FLY • POP RED BOMBS BEFORE 0!",
          style = MaterialTheme.typography.labelMedium,
          color = SpectralCyan,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
      }
    }

    // Pause / Victory / Game Over Modal Overlays
    if (snapshot.status != GameStatus.PLAYING) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(VoidMidnight.copy(alpha = 0.74f))
          .padding(24.dp),
        contentAlignment = Alignment.Center
      ) {
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = CryptSurface,
          border = BorderStroke(1.5.dp, levelSpec.accentColor.copy(alpha = 0.75f)),
          modifier = Modifier.widthIn(max = 420.dp)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            when (snapshot.status) {
              GameStatus.PAUSED -> {
                Text(
                  text = "PAUSED",
                  style = MaterialTheme.typography.displaySmall,
                  color = SpectralCyan
                )
                Text(
                  text = "Level ${levelSpec.number} · ${levelSpec.name}",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                  onClick = {
                    engine.resume()
                    snapshot = engine.snapshot()
                  },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("resume_button")
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.resume_game), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = { attemptKey++ },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pause_retry_button")
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.retry_level))
                }
                OutlinedButton(
                  onClick = onExitToCampaign,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pause_exit_button")
                ) {
                  Text(stringResource(R.string.back_to_map))
                }
              }

              GameStatus.LEVEL_COMPLETE -> {
                val stars = engine.computeStars()
                Text(
                  text = "REALM CLEARED!",
                  style = MaterialTheme.typography.displaySmall,
                  color = EctoplasmGreen
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  for (s in 1..3) {
                    Icon(
                      imageVector = if (s <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                      contentDescription = null,
                      tint = if (s <= stars) SolarAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(36.dp)
                    )
                  }
                }
                Text(
                  text = "Score: ${snapshot.score}  •  Green Money: +$${snapshot.coins}\nMax Gun Tier: Lv.${engine.getMaxWeaponTierReached()}",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  textAlign = TextAlign.Center
                )
                if (levelSpec.number < 15) {
                  Button(
                    onClick = { onSelectLevel(levelSpec.number + 1) },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = EctoplasmGreen,
                      contentColor = VoidMidnight
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(52.dp)
                      .testTag("next_level_button")
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.next_level), fontWeight = FontWeight.Bold)
                  }
                }
                OutlinedButton(
                  onClick = { attemptKey++ },
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("victory_retry_button")
                ) {
                  Text(stringResource(R.string.retry_level))
                }
                OutlinedButton(
                  onClick = onExitToCampaign,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("victory_map_button")
                ) {
                  Text(stringResource(R.string.back_to_map))
                }
              }

              GameStatus.GAME_OVER -> {
                Text(
                  text = "NO LIVES LEFT",
                  style = MaterialTheme.typography.displaySmall,
                  color = CrimsonBlast
                )
                Text(
                  text = "Reached ${(snapshot.distanceProgress * 100).toInt()}% of ${levelSpec.name}\nScore: ${snapshot.score}  •  Money: +$${snapshot.coins}",
                  style = MaterialTheme.typography.bodyLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center
                )
                Button(
                  onClick = { attemptKey++ },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = SpectralCyan,
                    contentColor = VoidMidnight
                  ),
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("gameover_retry_button")
                ) {
                  Icon(Icons.Rounded.Refresh, contentDescription = null)
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.retry_level), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                  onClick = onExitToCampaign,
                  shape = RoundedCornerShape(14.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("gameover_map_button")
                ) {
                  Text(stringResource(R.string.back_to_map))
                }
              }

              GameStatus.PLAYING -> Unit
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FractionalHeartIcon(fill: Float) {
  Box(modifier = Modifier.size(20.dp)) {
    Icon(
      imageVector = Icons.Rounded.FavoriteBorder,
      contentDescription = "Heart container",
      tint = CrimsonBlast.copy(alpha = 0.45f),
      modifier = Modifier.fillMaxSize()
    )
    if (fill > 0.01f) {
      Icon(
        imageVector = Icons.Rounded.Favorite,
        contentDescription = null,
        tint = CrimsonBlast,
        modifier = Modifier
          .fillMaxSize()
          .drawWithContent {
            clipRect(right = size.width * fill.coerceIn(0f, 1f)) {
              this@drawWithContent.drawContent()
            }
          }
      )
    }
  }
}

@Composable
private fun BuffPill(
  text: String,
  color: Color
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = VoidMidnight.copy(alpha = 0.78f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.8f))
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      color = color,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
    )
  }
}
