package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.GameRepository
import com.example.data.LevelRecord
import com.example.data.PlayerProfile
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GameViewModel(
  private val repository: GameRepository,
  private val currentUserId: String,
  private val initialDisplayName: String
) : ViewModel() {

  val profileState: StateFlow<UiState<PlayerProfile?>> = repository.observeProfile(currentUserId)
    .map<PlayerProfile?, UiState<PlayerProfile?>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing profile", rootError)
      emit(UiState.Error(rootError.message ?: "Failed to load player profile"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading
    )

  val levelRecordsState: StateFlow<UiState<List<LevelRecord>>> = repository.observeLevelRecords(currentUserId)
    .map<List<LevelRecord>, UiState<List<LevelRecord>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing level records", rootError)
      emit(UiState.Error(rootError.message ?: "Failed to load level progress"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading
    )

  private val _syncMessage = MutableStateFlow<String?>(null)
  val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

  init {
    viewModelScope.launch {
      repository.ensureProfile(initialDisplayName).onFailure { err ->
        _syncMessage.value = err.localizedMessage ?: "Unable to initialize cloud profile"
      }
    }
  }

  fun toggleSound(currentlyEnabled: Boolean) {
    viewModelScope.launch {
      repository.updateSoundEnabled(!currentlyEnabled).onFailure { err ->
        _syncMessage.value = err.localizedMessage ?: "Failed to update audio setting"
      }
    }
  }

  fun recordOutcome(
    levelNumber: Int,
    score: Long,
    coinsEarned: Long,
    stars: Int,
    completed: Boolean,
    maxWeaponTier: Int
  ) {
    viewModelScope.launch {
      repository.recordLevelOutcome(
        levelNumber = levelNumber,
        score = score,
        coinsEarned = coinsEarned,
        stars = stars,
        completed = completed,
        maxWeaponTier = maxWeaponTier
      ).onFailure { err ->
        _syncMessage.value = err.localizedMessage ?: "Failed to save level progress"
      }
    }
  }

  fun clearSyncMessage() {
    _syncMessage.value = null
  }

  private companion object {
    const val TAG = "GameViewModel"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
