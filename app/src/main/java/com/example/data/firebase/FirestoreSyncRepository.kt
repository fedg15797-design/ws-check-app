package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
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

    fun observeProfile(userId: String): Flow<UserCloudProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserCloudProfile::class.java,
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

    fun observeCheckBackups(userId: String): Flow<List<CheckBackup>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/check_backups"
        emitAll(
            db.collection("users").document(userId)
                .collection("check_backups")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CheckBackup::class.java,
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
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudNotes(userId: String): Flow<List<CloudNote>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/cloud_notes"
        emitAll(
            db.collection("users").document(userId)
                .collection("cloud_notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudNote::class.java,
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
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(
        userId: String,
        displayName: String,
        email: String,
        waUsername: String?,
        waUserId: String?,
        language: String,
        themeMode: String
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val safeName = displayName.trim().ifBlank { "WA User" }.take(80)
            val safeEmail = email.trim().ifBlank { "user@google.local" }.take(120)
            val safeLang = if (language == "bn") "bn" else "en"
            val safeTheme = if (themeMode in setOf("system", "light", "dark")) themeMode else "system"
            val safeWaUsername = waUsername?.trim()?.take(80)?.ifBlank { null }
            val safeWaUserId = waUserId?.trim()?.take(64)?.ifBlank { null }

            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "waUsername" to safeWaUsername,
                    "waUserId" to safeWaUserId,
                    "language" to safeLang,
                    "themeMode" to safeTheme,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "waUsername" to safeWaUsername,
                    "waUserId" to safeWaUserId,
                    "language" to safeLang,
                    "themeMode" to safeTheme,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCheckBackup(
        userId: String,
        title: String,
        checkedAt: String,
        hasWa: List<String>,
        noWa: List<String>,
        errorCount: Int,
        note: String?
    ): Result<Unit> {
        var docPath = "users/$userId/check_backups"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanTitle = title.trim().ifBlank { "WhatsApp Check Backup" }.take(120)
            val cleanCheckedAt = checkedAt.trim().ifBlank { "-" }.take(40)
            val cleanNote = note?.trim()?.take(500)?.ifBlank { null }

            val docRef = db.collection("users").document(uid).collection("check_backups").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "checkedAt" to cleanCheckedAt,
                "hasWaCount" to hasWa.size.coerceIn(0, 50000),
                "noWaCount" to noWa.size.coerceIn(0, 50000),
                "errorCount" to errorCount.coerceIn(0, 50000),
                "hasWaPreview" to hasWa.take(500),
                "noWaPreview" to noWa.take(500),
                "note" to cleanNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCheckBackup(
        userId: String,
        backupId: String,
        title: String,
        note: String
    ): Result<Unit> {
        val docPath = "users/$userId/check_backups/$backupId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(backupId.isNotBlank()) { "Backup ID must not be blank" }
            val cleanTitle = title.trim().ifBlank { "WhatsApp Check Backup" }.take(120)
            val cleanNote = note.trim().take(500)
            val docRef = db.collection("users").document(uid)
                .collection("check_backups").document(backupId)
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "note" to cleanNote,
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

    suspend fun deleteCheckBackup(userId: String, backupId: String): Result<Unit> {
        val docPath = "users/$userId/check_backups/$backupId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(backupId.isNotBlank()) { "Backup ID must not be blank" }
            db.collection("users").document(uid)
                .collection("check_backups").document(backupId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addCloudNote(
        userId: String,
        title: String,
        content: String,
        category: String,
        pinned: Boolean = false
    ): Result<Unit> {
        var docPath = "users/$userId/cloud_notes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(4000)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
            require(cleanContent.isNotEmpty()) { "Content cannot be empty" }
            val safeCategory = if (category in setOf("numbers", "support", "backup")) category else "numbers"

            val docRef = db.collection("users").document(uid).collection("cloud_notes").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "category" to safeCategory,
                    "pinned" to pinned,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCloudNote(
        userId: String,
        noteId: String,
        title: String,
        content: String,
        category: String,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(4000)
            require(cleanTitle.isNotEmpty()) { "Title cannot be empty" }
            require(cleanContent.isNotEmpty()) { "Content cannot be empty" }
            val safeCategory = if (category in setOf("numbers", "support", "backup")) category else "numbers"

            db.collection("users").document(uid)
                .collection("cloud_notes").document(noteId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "category" to safeCategory,
                        "pinned" to pinned,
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

    suspend fun toggleCloudNotePinned(
        userId: String,
        noteId: String,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            db.collection("users").document(uid)
                .collection("cloud_notes").document(noteId)
                .update(
                    mapOf(
                        "pinned" to pinned,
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

    suspend fun deleteCloudNote(userId: String, noteId: String): Result<Unit> {
        val docPath = "users/$userId/cloud_notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(noteId.isNotBlank()) { "Note ID must not be blank" }
            db.collection("users").document(uid)
                .collection("cloud_notes").document(noteId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
