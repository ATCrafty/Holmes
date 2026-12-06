package com.example.data.repository

import android.content.Context
import com.example.auth.resolveFirestoreDatabaseId
import com.example.data.model.InvestigationResult
import com.example.data.model.KeyFact
import com.example.data.model.SavedInvestigation
import com.example.data.model.WebSource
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

class InvestigationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            resolveFirestoreDatabaseId(context.applicationContext)
                ?: throw IllegalStateException("Firestore database ID not configured."),
        ),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google before accessing your Casebook.")

    fun observeSavedInvestigations(userId: String): Flow<List<SavedInvestigation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid/investigations"
        emitAll(
            db.collection("users").document(uid).collection("investigations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { querySnapshot ->
                    querySnapshot.documents.mapNotNull { doc -> doc.toSavedInvestigation() }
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
                },
        )
    }

    suspend fun saveInvestigation(
        userId: String,
        result: InvestigationResult,
    ): Result<String> {
        var docPath = "users/$userId/investigations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val cleanQuery = result.query.trim().take(240).ifBlank { "Untitled Investigation" }
            val cleanVerdict = result.verdict.trim().take(800).ifBlank { "Summary extracted from web sources." }
            val cleanSummary = result.executiveSummary.trim().take(8000).ifBlank { cleanVerdict }
            val cleanFacts = result.keyFacts.take(12).map { it.toMap() }
            val cleanPros = result.pros.take(8).map { it.take(300) }
            val cleanCons = result.cons.take(8).map { it.take(300) }
            val cleanFollowUps = result.followUpQueries.take(6).map { it.take(200) }
            val cleanSources = result.sources.take(25).map { it.toMap() }
            val safeSourceCount = result.sources.size.coerceIn(0, 100)

            val docRef = db.collection("users").document(uid).collection("investigations").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "query" to cleanQuery,
                "verdict" to cleanVerdict,
                "executiveSummary" to cleanSummary,
                "keyFacts" to cleanFacts,
                "pros" to cleanPros,
                "cons" to cleanCons,
                "followUpQueries" to cleanFollowUps,
                "sources" to cleanSources,
                "sourceCount" to safeSourceCount,
                "pinned" to result.pinned,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun togglePinned(
        userId: String,
        investigationId: String,
        pinned: Boolean,
    ): Result<Unit> {
        var docPath = "users/$userId/investigations/$investigationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user update." }
            require(investigationId.isNotBlank()) { "Investigation ID must not be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document(investigationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameInvestigation(
        userId: String,
        investigationId: String,
        newTitle: String,
    ): Result<Unit> {
        var docPath = "users/$userId/investigations/$investigationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user rename." }
            val cleanTitle = newTitle.trim().take(240)
            require(investigationId.isNotBlank() && cleanTitle.isNotBlank()) {
                "Investigation ID and new title must not be blank."
            }
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document(investigationId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "query" to cleanTitle,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInvestigation(
        userId: String,
        investigationId: String,
    ): Result<Unit> {
        var docPath = "users/$userId/investigations/$investigationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(investigationId.isNotBlank()) { "Investigation ID must not be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("investigations").document(investigationId)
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

    suspend fun deleteAllUserInvestigations(userId: String): Result<Int> {
        val path = "users/$userId/investigations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            val snap = db.collection("users").document(uid).collection("investigations").get().await()
            var deleted = 0
            for (doc in snap.documents) {
                doc.reference.delete().await()
                deleted++
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toSavedInvestigation(): SavedInvestigation? {
        val data = data ?: return null
        val rawFacts = (data["keyFacts"] as? List<*>)?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { KeyFact.fromMap(it) }
        }.orEmpty()
        val rawPros = (data["pros"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawCons = (data["cons"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawFollowUps = (data["followUpQueries"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
        val rawSources = (data["sources"] as? List<*>)?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { WebSource.fromMap(it) }
        }.orEmpty()

        return SavedInvestigation(
            id = id,
            userId = (data["userId"] as? String).orEmpty(),
            query = (data["query"] as? String).orEmpty(),
            verdict = (data["verdict"] as? String).orEmpty(),
            executiveSummary = (data["executiveSummary"] as? String).orEmpty(),
            keyFacts = rawFacts,
            pros = rawPros,
            cons = rawCons,
            followUpQueries = rawFollowUps,
            sources = rawSources,
            sourceCount = (data["sourceCount"] as? Number)?.toInt() ?: rawSources.size,
            pinned = (data["pinned"] as? Boolean) ?: false,
            createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }
}
