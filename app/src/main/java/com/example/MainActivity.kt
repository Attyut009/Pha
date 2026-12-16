package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GameRepository
import com.example.data.UiState
import com.example.ui.AuthScreen
import com.example.ui.CampaignScreen
import com.example.ui.GameScreen
import com.example.ui.GameViewModel
import com.example.ui.theme.PhantomJetTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      PhantomJetTheme {
        AppContent()
      }
    }
  }
}

@Composable
private fun AppContent() {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose {
      Firebase.auth.removeAuthStateListener(listener)
    }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(
      onAuthSuccess = {
        currentUser = Firebase.auth.currentUser
      }
    )
  } else {
    val uid = user.uid
    val displayName = user.displayName ?: "Phantom Pilot"
    key(uid) {
      AuthenticatedApp(
        currentUserId = uid,
        initialDisplayName = displayName
      )
    }
  }
}

@Composable
private fun AuthenticatedApp(
  currentUserId: String,
  initialDisplayName: String
) {
  val viewModel: GameViewModel = viewModel(
    key = currentUserId,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val repository = GameRepository(app.applicationContext)
        GameViewModel(
          repository = repository,
          currentUserId = currentUserId,
          initialDisplayName = initialDisplayName
        )
      }
    }
  )

  val profileState by viewModel.profileState.collectAsStateWithLifecycle()
  val recordsState by viewModel.levelRecordsState.collectAsStateWithLifecycle()
  val syncMessage by viewModel.syncMessage.collectAsStateWithLifecycle()

  var activeLevelNumber by remember { mutableStateOf<Int?>(null) }
  val soundEnabled = (profileState as? UiState.Success)?.data?.soundEnabled ?: true

  val levelToPlay = activeLevelNumber
  if (levelToPlay == null) {
    CampaignScreen(
      profileState = profileState,
      recordsState = recordsState,
      syncMessage = syncMessage,
      onDismissSyncMessage = viewModel::clearSyncMessage,
      onToggleSound = { current -> viewModel.toggleSound(current) },
      onStartLevel = { level -> activeLevelNumber = level }
    )
  } else {
    GameScreen(
      levelNumber = levelToPlay,
      soundEnabled = soundEnabled,
      onToggleSound = { viewModel.toggleSound(soundEnabled) },
      onSaveOutcome = { lvl, score, coins, stars, completed, maxTier ->
        viewModel.recordOutcome(lvl, score, coins, stars, completed, maxTier)
      },
      onSelectLevel = { nextLevel -> activeLevelNumber = nextLevel },
      onExitToCampaign = { activeLevelNumber = null }
    )
  }
}
