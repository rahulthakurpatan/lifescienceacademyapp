package com.example.data.remote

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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class UserCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUid(expectedUid: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(currentUid == expectedUid) { "Signed-in user changed; refusing cross-user operation." }
        return currentUid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireMatchingUid(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeChapterProgress(userId: String): Flow<Map<String, ChapterProgress>> = flow {
        val uid = requireMatchingUid(userId)
        val path = "users/$uid/chapterProgress"
        emitAll(
            db.collection("users").document(uid).collection("chapterProgress")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChapterProgress::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.chapterId }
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

    suspend fun ensureProfileInitialized(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireMatchingUid(userId)
            val user = auth.currentUser ?: error("Missing authenticated user")
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = user.displayName?.trim()?.take(120).takeUnless { it.isNullOrBlank() } ?: "Life Science Scholar"
                val safeEmail = user.email?.trim()?.take(200)?.takeIf { it.isNotBlank() }
                val safePhoto = user.photoUrl?.toString()?.trim()?.take(500)?.takeIf { it.isNotBlank() }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to safePhoto,
                    "targetExam" to TargetExam.CSIR_NET.name,
                    "dailyGoalMinutes" to 45L,
                    "streakDays" to 0L,
                    "githubPagesUrl" to UserProfile.DEFAULT_GITHUB_PAGES_URL,
                    "subscriptionTier" to SubscriptionTier.FREE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudyPreferences(
        userId: String,
        targetExam: TargetExam? = null,
        dailyGoalMinutes: Int? = null,
        githubPagesUrl: String? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireMatchingUid(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (targetExam != null) {
                updates["targetExam"] = targetExam.name
            }
            if (dailyGoalMinutes != null) {
                updates["dailyGoalMinutes"] = dailyGoalMinutes.coerceIn(15, 480).toLong()
            }
            if (githubPagesUrl != null) {
                updates["githubPagesUrl"] = githubPagesUrl.trim().take(300)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordChapterStudy(
        userId: String,
        currentProfile: UserProfile?,
        chapterId: String,
        unitId: Int,
        status: ChapterStatus,
        scrollPercent: Int,
        bookmarked: Boolean
    ): Result<Unit> {
        val progressPath = "users/$userId/chapterProgress/$chapterId"
        return try {
            val uid = requireMatchingUid(userId)
            require(chapterId.matches(VALID_ID_REGEX)) { "Invalid chapter ID format" }
            val clampedUnit = unitId.coerceIn(1, 14).toLong()
            val clampedScroll = scrollPercent.coerceIn(0, 100).toLong()

            val progressRef = db.collection("users").document(uid)
                .collection("chapterProgress").document(chapterId)
            val existingProgress = progressRef.get().await()

            if (!existingProgress.exists()) {
                val createPayload = mapOf(
                    "unitId" to clampedUnit,
                    "status" to status.name,
                    "scrollPercent" to clampedScroll,
                    "bookmarked" to bookmarked,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                progressRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "status" to status.name,
                    "scrollPercent" to clampedScroll,
                    "bookmarked" to bookmarked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                progressRef.update(updatePayload).await()
            }

            // Update user's streak and lastStudiedChapterId if profile exists
            if (currentProfile != null) {
                val todayKey = formatDateKey(Date())
                val yesterdayKey = formatDateKey(
                    Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
                )
                val nextStreak = when (currentProfile.lastStudiedDateKey) {
                    todayKey -> currentProfile.streakDays.coerceAtLeast(1L)
                    yesterdayKey -> (currentProfile.streakDays + 1L).coerceAtMost(3650L)
                    else -> 1L
                }
                val profileUpdates = mapOf(
                    "streakDays" to nextStreak,
                    "lastStudiedChapterId" to chapterId.take(128),
                    "lastStudiedDateKey" to todayKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("users").document(uid).update(profileUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, progressPath)
            Result.failure(e)
        }
    }

    suspend fun syncSubscriptionEntitlement(
        userId: String,
        tier: SubscriptionTier,
        productId: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireMatchingUid(userId)
            val updates = mutableMapOf<String, Any>(
                "subscriptionTier" to tier.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!productId.isNullOrBlank()) {
                updates["subscriptionProductId"] = productId.trim().take(128)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserCloudData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireMatchingUid(userId)
            val progressDocs = db.collection("users").document(uid)
                .collection("chapterProgress")
                .get()
                .await()
            if (!progressDocs.isEmpty) {
                val batch = db.batch()
                progressDocs.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun formatDateKey(date: Date): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(date)
    }

    companion object {
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
