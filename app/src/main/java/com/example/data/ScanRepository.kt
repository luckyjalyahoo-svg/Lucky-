package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.FollowUpMessage
import com.example.model.ScanCategory
import com.example.model.ScanRecord
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.io.File

class ScanRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your scans.")

    private fun scansCollection(userId: String) =
        db.collection("users").document(userId).collection("scans")

    fun observeScans(userId: String): Flow<List<ScanRecord>> = flow {
        val path = "users/$userId/scans"
        emitAll(
            scansCollection(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScanRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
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

    fun observeMessages(userId: String, scanId: String): Flow<List<FollowUpMessage>> = flow {
        val path = "users/$userId/scans/$scanId/messages"
        emitAll(
            scansCollection(userId)
                .document(scanId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FollowUpMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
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

    fun newScanId(userId: String): String = scansCollection(userId).document().id

    suspend fun saveScan(scanId: String, record: ScanRecord): Result<ScanRecord> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank." }
            val docRef = scansCollection(uid).document(scanId)
            docPath = docRef.path

            val sanitizedCategory = ScanCategory.fromKey(record.category).key
            val sanitizedLanguage = if (record.language == "hi") "hi" else "en"

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "objectName" to record.objectName.trim().take(160).ifEmpty { "Unknown Object" },
                "category" to sanitizedCategory,
                "confidence" to record.confidence.trim().take(40).ifEmpty { "Medium" },
                "language" to sanitizedLanguage,
                "summary" to record.summary.trim().take(1000).ifEmpty { "Detailed scan analysis." },
                "scienceExplanation" to record.scienceExplanation.trim().take(4000),
                "technologyDetails" to record.technologyDetails.trim().take(4000),
                "historyOrigin" to record.historyOrigin.trim().take(4000),
                "usesList" to record.usesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                "advantagesList" to record.advantagesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                "disadvantagesList" to record.disadvantagesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                "positiveEffects" to record.positiveEffects.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                "negativeEffects" to record.negativeEffects.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                "pinned" to record.pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!record.localImagePath.isNullOrBlank()) {
                payload["localImagePath"] = record.localImagePath.take(300)
            }

            docRef.set(payload).await()
            val saved = record.copy(
                id = scanId,
                userId = uid,
                category = sanitizedCategory,
                language = sanitizedLanguage,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePin(scanId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank." }
            val docRef = scansCollection(uid).document(scanId)
            docPath = docRef.path
            docRef.update(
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

    suspend fun updateExplanation(scanId: String, updated: ScanRecord): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank." }
            val docRef = scansCollection(uid).document(scanId)
            docPath = docRef.path
            val sanitizedCategory = ScanCategory.fromKey(updated.category).key
            val sanitizedLanguage = if (updated.language == "hi") "hi" else "en"
            docRef.update(
                mapOf(
                    "objectName" to updated.objectName.trim().take(160).ifEmpty { "Unknown Object" },
                    "category" to sanitizedCategory,
                    "confidence" to updated.confidence.trim().take(40).ifEmpty { "High" },
                    "language" to sanitizedLanguage,
                    "summary" to updated.summary.trim().take(1000).ifEmpty { "Summary" },
                    "scienceExplanation" to updated.scienceExplanation.trim().take(4000),
                    "technologyDetails" to updated.technologyDetails.trim().take(4000),
                    "historyOrigin" to updated.historyOrigin.trim().take(4000),
                    "usesList" to updated.usesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                    "advantagesList" to updated.advantagesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                    "disadvantagesList" to updated.disadvantagesList.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                    "positiveEffects" to updated.positiveEffects.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
                    "negativeEffects" to updated.negativeEffects.map { it.trim().take(500) }.filter { it.isNotEmpty() }.take(12),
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

    suspend fun deleteScan(scanId: String, localImagePath: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank." }
            val scanRef = scansCollection(uid).document(scanId)
            docPath = scanRef.path

            // Delete follow-up messages subcollection first so no orphans remain
            val messages = scanRef.collection("messages").get().await()
            messages.documents.forEach { msgDoc ->
                msgDoc.reference.delete().await()
            }
            scanRef.delete().await()

            if (!localImagePath.isNullOrBlank()) {
                runCatching { File(localImagePath).delete() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        scanId: String,
        role: String,
        text: String,
        languageCode: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/scans/$scanId/messages"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank()) { "Scan ID must not be blank." }
            val sanitizedRole = if (role == "model") "model" else "user"
            val sanitizedLanguage = if (languageCode == "hi") "hi" else "en"
            val msgRef = scansCollection(uid).document(scanId).collection("messages").document()
            docPath = msgRef.path
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "role" to sanitizedRole,
                    "text" to text.trim().take(6000),
                    "language" to sanitizedLanguage,
                    "createdAt" to FieldValue.serverTimestamp()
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
}
