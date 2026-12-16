package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.LevelRecord
import com.example.data.PlayerProfile
import com.example.data.UiState
import com.example.data.signOut
import com.example.game.DifficultyTier
import com.example.game.LevelCatalog
import com.example.game.LevelSpec
import com.example.ui.theme.CrimsonBlast
import com.example.ui.theme.CryptSurface
import com.example.ui.theme.CryptSurfaceElevated
import com.example.ui.theme.EctoplasmGreen
import com.example.ui.theme.EmberOrange
import com.example.ui.theme.GhostBlue
import com.example.ui.theme.HauntedOutline
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpectralCyan
import com.example.ui.theme.VoidMidnight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignScreen(
  profileState: UiState<PlayerProfile?>,
  recordsState: UiState<List<LevelRecord>>,
  syncMessage: String?,
  onDismissSyncMessage: () -> Unit,
  onToggleSound: (Boolean) -> Unit,
  onStartLevel: (Int) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var showGuideSheet by remember { mutableStateOf(false) }

  val profile = (profileState as? UiState.Success)?.data
  val records = (recordsState as? UiState.Success)?.data.orEmpty()
  val recordByLevel = remember(records) { records.associateBy { it.levelNumber.toInt() } }

  val highestUnlocked = (profile?.highestUnlockedLevel ?: 1L).toInt().coerceIn(1, 15)
  val soundEnabled = profile?.soundEnabled ?: true
  val totalCoins = profile?.totalCoins ?: 0L
  val totalScore = profile?.totalScore ?: 0L
  val pilotName = profile?.displayName ?: "Phantom Pilot"

  Scaffold(
    containerColor = VoidMidnight,
    contentWindowInsets = WindowInsets.safeDrawing
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(VoidMidnight, Color(0xFF170D33), VoidMidnight)
          )
        )
        .padding(innerPadding)
    ) {
      if (profileState is UiState.Loading && recordsState is UiState.Loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = SpectralCyan)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = "Summoning haunted realms...",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val columns = when {
            maxWidth >= 900.dp -> 3
            maxWidth >= 600.dp -> 2
            else -> 1
          }

          LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
          ) {
            item(span = { GridItemSpan(columns) }) {
              CampaignTopHeader(
                pilotName = pilotName,
                totalCoins = totalCoins,
                totalScore = totalScore,
                soundEnabled = soundEnabled,
                onToggleSound = { onToggleSound(soundEnabled) },
                onOpenGuide = { showGuideSheet = true },
                onSignOut = {
                  signOut(credentialManager = credentialManager, scope = scope)
                }
              )
            }

            if (syncMessage != null) {
              item(span = { GridItemSpan(columns) }) {
                Surface(
                  color = CrimsonBlast.copy(alpha = 0.18f),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, CrimsonBlast.copy(alpha = 0.6f)),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDismissSyncMessage() }
                ) {
                  Text(
                    text = "$syncMessage (tap to dismiss)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                  )
                }
              }
            }

            if (profileState is UiState.Error || recordsState is UiState.Error) {
              val errMsg = (profileState as? UiState.Error)?.message
                ?: (recordsState as? UiState.Error)?.message
                ?: "Cloud sync warning"
              item(span = { GridItemSpan(columns) }) {
                Surface(
                  color = EmberOrange.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(14.dp),
                  border = BorderStroke(1.dp, EmberOrange.copy(alpha = 0.55f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    text = errMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                  )
                }
              }
            }

            item(span = { GridItemSpan(columns) }) {
              val featuredLevel = LevelCatalog.forLevel(highestUnlocked)
              FeaturedMissionCard(
                level = featuredLevel,
                onLaunch = { onStartLevel(featuredLevel.number) }
              )
            }

            item(span = { GridItemSpan(columns) }) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "15 HAUNTED LEVELS",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                  text = "$highestUnlocked / 15 UNLOCKED",
                  style = MaterialTheme.typography.labelMedium,
                  color = SpectralCyan
                )
              }
            }

            items(LevelCatalog.levels, key = { it.number }) { level ->
              val isUnlocked = level.number <= highestUnlocked
              val record = recordByLevel[level.number]
              LevelCard(
                level = level,
                record = record,
                unlocked = isUnlocked,
                onClick = { if (isUnlocked) onStartLevel(level.number) }
              )
            }
          }
        }
      }
    }
  }

  if (showGuideSheet) {
    ModalBottomSheet(
      onDismissRequest = { showGuideSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = CryptSurface,
      contentColor = MaterialTheme.colorScheme.onSurface
    ) {
      BubbleGuideSheetContent(onClose = { showGuideSheet = false })
    }
  }
}

@Composable
private fun CampaignTopHeader(
  pilotName: String,
  totalCoins: Long,
  totalScore: Long,
  soundEnabled: Boolean,
  onToggleSound: () -> Unit,
  onOpenGuide: () -> Unit,
  onSignOut: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = CryptSurface,
    border = BorderStroke(1.dp, HauntedOutline),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "PHANTOM JET",
            style = MaterialTheme.typography.displaySmall,
            color = SpectralCyan
          )
          Text(
            text = "Pilot: $pilotName",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
          IconButton(
            onClick = onToggleSound,
            modifier = Modifier.testTag("campaign_sound_toggle")
          ) {
            Icon(
              imageVector = if (soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
              contentDescription = stringResource(R.string.toggle_sound),
              tint = if (soundEnabled) SpectralCyan else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          IconButton(
            onClick = onOpenGuide,
            modifier = Modifier.testTag("bubble_guide_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
              contentDescription = stringResource(R.string.bubble_guide),
              tint = SolarAmber
            )
          }
          IconButton(
            onClick = onSignOut,
            modifier = Modifier.testTag("sign_out_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Logout,
              contentDescription = stringResource(R.string.sign_out),
              tint = CrimsonBlast
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        StatChip(
          label = "GREEN MONEY",
          value = "$$totalCoins",
          accent = EctoplasmGreen,
          modifier = Modifier.weight(1f)
        )
        StatChip(
          label = "TOTAL SCORE",
          value = totalScore.toString(),
          accent = SpectralCyan,
          modifier = Modifier.weight(1f)
        )
      }
    }
  }
}

@Composable
private fun StatChip(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = CryptSurfaceElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge,
        color = accent
      )
    }
  }
}

@Composable
private fun FeaturedMissionCard(
  level: LevelSpec,
  onLaunch: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = CryptSurfaceElevated,
    border = BorderStroke(1.5.dp, level.accentColor.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Box(
      modifier = Modifier
        .background(
          Brush.horizontalGradient(
            listOf(level.skyBottom.copy(alpha = 0.9f), CryptSurface)
          )
        )
        .padding(18.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "NEXT MISSION • LEVEL ${level.number}",
            style = MaterialTheme.typography.labelMedium,
            color = level.accentColor
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = level.name,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
          )
          Text(
            text = "${level.biomeTitle} · ${level.difficulty.label}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Button(
          onClick = onLaunch,
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = level.accentColor,
            contentColor = VoidMidnight
          ),
          modifier = Modifier
            .height(50.dp)
            .testTag("play_next_level_button")
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "FLY",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
private fun LevelCard(
  level: LevelSpec,
  record: LevelRecord?,
  unlocked: Boolean,
  onClick: () -> Unit
) {
  val diffColor = when (level.difficulty) {
    DifficultyTier.HAUNTED -> EctoplasmGreen
    DifficultyTier.EERIE -> SpectralCyan
    DifficultyTier.CURSED -> SolarAmber
    DifficultyTier.NIGHTMARE -> EmberOrange
    DifficultyTier.ABYSSAL -> CrimsonBlast
  }
  val stars = (record?.stars ?: 0L).toInt().coerceIn(0, 3)

  Surface(
    shape = RoundedCornerShape(18.dp),
    color = if (unlocked) CryptSurface else CryptSurface.copy(alpha = 0.55f),
    border = BorderStroke(
      width = if (unlocked) 1.2.dp else 1.dp,
      color = if (unlocked) level.accentColor.copy(alpha = 0.55f) else HauntedOutline.copy(alpha = 0.5f)
    ),
    modifier = Modifier
      .fillMaxWidth()
      .alpha(if (unlocked) 1f else 0.65f)
      .clip(RoundedCornerShape(18.dp))
      .clickable(enabled = unlocked, onClick = onClick)
      .testTag("level_card_${level.number}")
  ) {
    Row(
      modifier = Modifier
        .background(
          Brush.horizontalGradient(
            listOf(level.skyBottom.copy(alpha = if (unlocked) 0.55f else 0.25f), Color.Transparent)
          )
        )
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(if (unlocked) level.accentColor.copy(alpha = 0.2f) else CryptSurfaceElevated)
          .border(1.dp, if (unlocked) level.accentColor else HauntedOutline, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
      ) {
        if (unlocked) {
          Text(
            text = level.number.toString().padStart(2, '0'),
            style = MaterialTheme.typography.titleLarge,
            color = level.accentColor
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = "Locked",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = level.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
          )
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = diffColor.copy(alpha = 0.16f)
          ) {
            Text(
              text = level.difficulty.label,
              style = MaterialTheme.typography.labelMedium,
              color = diffColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }

        Text(
          text = level.biomeTitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (s in 1..3) {
              Icon(
                imageVector = if (s <= stars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = null,
                tint = if (s <= stars) SolarAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
              )
            }
          }
          if (record != null && record.bestScore > 0L) {
            Text(
              text = "BEST ${record.bestScore}",
              style = MaterialTheme.typography.labelMedium,
              color = SpectralCyan
            )
          }
        }
      }

      if (unlocked) {
        Surface(
          shape = CircleShape,
          color = level.accentColor.copy(alpha = 0.2f),
          modifier = Modifier.size(40.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = "Play Level ${level.number}",
              tint = level.accentColor,
              modifier = Modifier.size(22.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BubbleGuideSheetContent(
  onClose: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SpectralCyan)
      Text(
        text = "PILOT & BUBBLE FIELD GUIDE",
        style = MaterialTheme.typography.titleLarge,
        color = SpectralCyan
      )
    }

    Text(
      text = "Touch anywhere on the screen to fire your jetpack booster—each tap lifts you higher while your gun auto-fires continuously. You start every level with 4 Hearts and 2 Lives.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    GuideRow("Green Money ($)", "Collect to earn $25 & upgrade your gun (up to Lv.5 Overdrive).", EctoplasmGreen)
    GuideRow("Red Bomb (3-2-1)", "Shoot before countdown hits 0! Blast decreases health by 50% (2 Hearts).", CrimsonBlast)
    GuideRow("Blue Ghost", "Shoot for points. Touching drains health by 10%.", GhostBlue)
    GuideRow("Yellow Size+", "Spawns often! Temporarily grows pilot & bullets larger.", SolarAmber)
    GuideRow("Orange Clone (x2)", "Multiplies your pilot with synchronized firing clones!", EmberOrange)

    Spacer(modifier = Modifier.height(4.dp))

    Button(
      onClick = onClose,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .height(50.dp)
        .testTag("close_guide_button")
    ) {
      Icon(Icons.Rounded.MonetizationOn, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("READY TO FLY", style = MaterialTheme.typography.titleMedium)
    }
    Spacer(modifier = Modifier.height(10.dp))
  }
}

@Composable
private fun GuideRow(
  title: String,
  desc: String,
  color: Color
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = CryptSurfaceElevated,
    border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Box(
        modifier = Modifier
          .size(16.dp)
          .clip(CircleShape)
          .background(color)
      )
      Column {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = color)
        Text(
          text = desc,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
      }
    }
  }
}
