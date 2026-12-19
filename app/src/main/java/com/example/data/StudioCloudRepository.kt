package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.StyleStrength
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val defaultStyleId: String? = null,
    val defaultStrength: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudCreation(
    @DocumentId val id: String = "",
    val type: String = CreationTypes.STYLE_TRANSFER,
    val title: String = "",
    val prompt: String = "",
    val styleName: String? = null,
    val textContent: String? = null,
    val localFileName: String? = null,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class StudioCloudRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun creationsCollection(uid: String) =
        db.collection("users").document(uid).collection("creations")

    private fun profileDocument(uid: String) =
        db.collection("users").document(uid)

    fun observeCreations(userId: String): Flow<List<CloudCreation>> = flow {
        val path = "users/$userId/creations"
        emitAll(
            creationsCollection(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudCreation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun ensureUserProfile(
        displayName: String,
        defaultStyleId: String,
        defaultStrength: StyleStrength
    ): Result<UserProfile?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = profileDocument(uid)
            docPath = ref.path
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                val profile = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                Result.success(profile)
            } else {
                val safeName = displayName.trim().ifBlank { "Creator" }.take(80)
                val payload = mapOf(
                    "displayName" to safeName,
                    "defaultStyleId" to defaultStyleId.take(60),
                    "defaultStrength" to defaultStrength.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Result.success(
                    UserProfile(
                        id = uid,
                        displayName = safeName,
                        defaultStyleId = defaultStyleId.take(60),
                        defaultStrength = defaultStrength.name
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStylePreferences(
        defaultStyleId: String,
        defaultStrength: StyleStrength
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = profileDocument(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "defaultStyleId" to defaultStyleId.take(60),
                    "defaultStrength" to defaultStrength.name,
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

    suspend fun addCreation(
        type: String,
        title: String,
        prompt: String,
        styleName: String? = null,
        textContent: String? = null,
        localFileName: String? = null
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations"
        return try {
            val uid = requireUserId()
            require(type in setOf(CreationTypes.STYLE_TRANSFER, CreationTypes.AI_EDIT, CreationTypes.IMAGE_GEN, CreationTypes.TEXT_EDIT)) {
                "Unsupported creation type: $type"
            }
            val safeTitle = title.trim().ifBlank { "Untitled Creation" }.take(100)
            val safePrompt = prompt.trim().take(2000)

            val docRef = creationsCollection(uid).document()
            docPath = docRef.path

            val payload = linkedMapOf<String, Any?>(
                "type" to type,
                "title" to safeTitle,
                "prompt" to safePrompt,
                "styleName" to styleName?.take(60)?.ifBlank { null },
                "textContent" to textContent?.take(20000)?.ifBlank { null },
                "localFileName" to localFileName?.take(120)?.ifBlank { null },
                "favorite" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(creationId: String, favorite: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations/$creationId"
        return try {
            val uid = requireUserId()
            require(creationId.isNotBlank()) { "Creation ID must not be blank" }
            val docRef = creationsCollection(uid).document(creationId)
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

    suspend fun deleteCreation(creationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations/$creationId"
        return try {
            val uid = requireUserId()
            require(creationId.isNotBlank()) { "Creation ID must not be blank" }
            val docRef = creationsCollection(uid).document(creationId)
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

    suspend fun clearAllCreations(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/creations"
        return try {
            val uid = requireUserId()
            path = "users/$uid/creations"
            val snapshot = creationsCollection(uid).limit(100).get().await()
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                snapshot.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
