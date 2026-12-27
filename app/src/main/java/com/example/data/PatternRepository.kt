package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class PatternRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google hesabı ile giriş yapmanız gerekiyor.")
    }

    fun observePatterns(userId: String): Flow<List<VibrationPattern>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Oturum değişti; yetkisiz veri okuma engellendi." }
        val path = "users/$uid/patterns"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("patterns")
                .snapshots()
                .map { snapshot ->
                    snapshot
                        .toObjects(
                            VibrationPattern::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        .sortedWith(
                            compareByDescending<VibrationPattern> { it.favorite }
                                .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPattern(
        userId: String,
        name: String,
        category: PatternCategory,
        speedMultiplier: Double,
        repeatLoop: Boolean,
        steps: List<PatternStep>
    ): Result<String> {
        var docPath = "users/$userId/patterns"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Oturum değişti; yazma işlemi iptal edildi." }

            val cleanName = name.trim()
            require(cleanName.length in PatternConstraints.MIN_NAME_LENGTH..PatternConstraints.MAX_NAME_LENGTH) {
                "Desen adı 1-60 karakter olmalıdır."
            }
            val boundedSteps = steps.take(PatternConstraints.MAX_STEPS)
            require(boundedSteps.size in PatternConstraints.MIN_STEPS..PatternConstraints.MAX_STEPS) {
                "Desen en az 1 adım içermelidir."
            }

            val durations = boundedSteps.map {
                it.durationMs.coerceIn(
                    PatternConstraints.MIN_STEP_DURATION_MS,
                    PatternConstraints.MAX_STEP_DURATION_MS
                )
            }
            val amplitudes = boundedSteps.map {
                it.amplitude.coerceIn(
                    PatternConstraints.MIN_AMPLITUDE,
                    PatternConstraints.MAX_AMPLITUDE
                ).toLong()
            }
            val totalDuration = durations.sum().coerceIn(
                PatternConstraints.MIN_TOTAL_DURATION_MS,
                PatternConstraints.MAX_TOTAL_DURATION_MS
            )
            val clampedSpeed = speedMultiplier.coerceIn(
                PatternConstraints.MIN_SPEED_MULTIPLIER,
                PatternConstraints.MAX_SPEED_MULTIPLIER
            )

            val docRef = db.collection("users").document(uid).collection("patterns").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "category" to category.raw,
                "speedMultiplier" to clampedSpeed,
                "repeatLoop" to repeatLoop,
                "favorite" to false,
                "durationsMs" to durations,
                "amplitudes" to amplitudes,
                "totalDurationMs" to totalDuration,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePattern(
        userId: String,
        patternId: String,
        name: String,
        category: PatternCategory,
        speedMultiplier: Double,
        repeatLoop: Boolean,
        favorite: Boolean,
        steps: List<PatternStep>
    ): Result<Unit> {
        var docPath = "users/$userId/patterns/$patternId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Oturum değişti; güncelleme iptal edildi." }
            require(patternId.isNotBlank()) { "Desen kimliği boş olamaz." }

            val cleanName = name.trim()
            require(cleanName.length in PatternConstraints.MIN_NAME_LENGTH..PatternConstraints.MAX_NAME_LENGTH) {
                "Desen adı 1-60 karakter olmalıdır."
            }
            val boundedSteps = steps.take(PatternConstraints.MAX_STEPS)
            require(boundedSteps.size in PatternConstraints.MIN_STEPS..PatternConstraints.MAX_STEPS) {
                "Desen en az 1 adım içermelidir."
            }

            val durations = boundedSteps.map {
                it.durationMs.coerceIn(
                    PatternConstraints.MIN_STEP_DURATION_MS,
                    PatternConstraints.MAX_STEP_DURATION_MS
                )
            }
            val amplitudes = boundedSteps.map {
                it.amplitude.coerceIn(
                    PatternConstraints.MIN_AMPLITUDE,
                    PatternConstraints.MAX_AMPLITUDE
                ).toLong()
            }
            val totalDuration = durations.sum().coerceIn(
                PatternConstraints.MIN_TOTAL_DURATION_MS,
                PatternConstraints.MAX_TOTAL_DURATION_MS
            )
            val clampedSpeed = speedMultiplier.coerceIn(
                PatternConstraints.MIN_SPEED_MULTIPLIER,
                PatternConstraints.MAX_SPEED_MULTIPLIER
            )

            val docRef = db.collection("users").document(uid)
                .collection("patterns").document(patternId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "category" to category.raw,
                    "speedMultiplier" to clampedSpeed,
                    "repeatLoop" to repeatLoop,
                    "favorite" to favorite,
                    "durationsMs" to durations,
                    "amplitudes" to amplitudes,
                    "totalDurationMs" to totalDuration,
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

    suspend fun toggleFavorite(
        userId: String,
        patternId: String,
        favorite: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/patterns/$patternId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Oturum değişti; güncelleme iptal edildi." }
            require(patternId.isNotBlank()) { "Desen kimliği boş olamaz." }

            val docRef = db.collection("users").document(uid)
                .collection("patterns").document(patternId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "favorite" to favorite,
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

    suspend fun deletePattern(userId: String, patternId: String): Result<Unit> {
        var docPath = "users/$userId/patterns/$patternId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Oturum değişti; silme iptal edildi." }
            require(patternId.isNotBlank()) { "Desen kimliği boş olamaz." }

            val docRef = db.collection("users").document(uid)
                .collection("patterns").document(patternId)
            docPath = docRef.path

            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
