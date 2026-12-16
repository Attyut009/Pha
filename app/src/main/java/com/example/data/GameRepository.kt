package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max

class GameRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
    require(userId.isNotBlank()) { "User ID must not be blank" }
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeLevelRecords(userId: String): Flow<List<LevelRecord>> = flow {
    require(userId.isNotBlank()) { "User ID must not be blank" }
    val path = "users/$userId/levelScores"
    emitAll(
      db.collection("users").document(userId).collection("levelScores")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(LevelRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.levelNumber }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun ensureProfile(displayNameRaw: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      val existing = userRef.get().await()
      if (!existing.exists()) {
        val safeName = displayNameRaw.trim().ifBlank { "Phantom Pilot" }.take(60)
        val payload = mapOf(
          "userId" to uid,
          "displayName" to safeName,
          "highestUnlockedLevel" to 1L,
          "totalCoins" to 0L,
          "totalScore" to 0L,
          "soundEnabled" to true,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        userRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun updateSoundEnabled(enabled: Boolean): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
    return try {
      val uid = requireUserId()
      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      userRef.update(
        mapOf(
          "soundEnabled" to enabled,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun recordLevelOutcome(
    levelNumber: Int,
    score: Long,
    coinsEarned: Long,
    stars: Int,
    completed: Boolean,
    maxWeaponTier: Int
  ): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/levelScores/level_$levelNumber"
    return try {
      val uid = requireUserId()
      val clampedLevel = levelNumber.coerceIn(1, 15)
      val clampedStars = stars.coerceIn(0, 3).toLong()
      val clampedTier = maxWeaponTier.coerceIn(1, 5).toLong()
      val clampedScore = score.coerceIn(0L, 100_000_000L)
      val clampedCoins = coinsEarned.coerceIn(0L, 10_000_000L)

      val levelDocRef = db.collection("users").document(uid)
        .collection("levelScores").document("level_$clampedLevel")
      docPath = levelDocRef.path

      val existingLevel = levelDocRef.get().await()
      if (!existingLevel.exists()) {
        val createPayload = mapOf(
          "userId" to uid,
          "levelNumber" to clampedLevel.toLong(),
          "bestScore" to clampedScore,
          "stars" to clampedStars,
          "completed" to completed,
          "maxWeaponTier" to clampedTier,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        levelDocRef.set(createPayload).await()
      } else {
        val prevBest = existingLevel.getLong("bestScore") ?: 0L
        val prevStars = existingLevel.getLong("stars") ?: 0L
        val prevCompleted = existingLevel.getBoolean("completed") ?: false
        val prevTier = existingLevel.getLong("maxWeaponTier") ?: 1L
        levelDocRef.update(
          mapOf(
            "bestScore" to max(prevBest, clampedScore),
            "stars" to max(prevStars, clampedStars),
            "completed" to (prevCompleted || completed),
            "maxWeaponTier" to max(prevTier, clampedTier),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }

      val userRef = db.collection("users").document(uid)
      docPath = userRef.path
      val userSnap = userRef.get().await()
      if (userSnap.exists()) {
        val prevUnlocked = (userSnap.getLong("highestUnlockedLevel") ?: 1L).toInt()
        val prevCoins = userSnap.getLong("totalCoins") ?: 0L
        val prevTotalScore = userSnap.getLong("totalScore") ?: 0L
        val nextUnlocked = if (completed) {
          max(prevUnlocked, (clampedLevel + 1).coerceAtMost(15)).toLong()
        } else {
          prevUnlocked.toLong()
        }
        userRef.update(
          mapOf(
            "highestUnlockedLevel" to nextUnlocked,
            "totalCoins" to (prevCoins + clampedCoins).coerceAtMost(100_000_000L),
            "totalScore" to (prevTotalScore + clampedScore).coerceAtMost(1_000_000_000L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }
}
