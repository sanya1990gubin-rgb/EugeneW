package com.example.core.sync

import android.content.Context
import com.example.R
import com.example.core.security.BrowserSecurity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

sealed interface SyncGroupsUiState {
    data object Loading : SyncGroupsUiState
    data class Success(val groups: List<SyncGroup>) : SyncGroupsUiState
    data class Error(val message: String) : SyncGroupsUiState
}

class GroupSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val random = SecureRandom()

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Требуется вход через Google")

    fun generateJoinCode(length: Int = 8): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(length) {
            repeat(length) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    fun observeMyGroups(uid: String): Flow<SyncGroupsUiState> = callbackFlow {
        val path = "groups"
        val listener = db.collection(path)
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(SyncGroupsUiState.Error(error.localizedMessage ?: "Не удалось загрузить группы"))
                    return@addSnapshotListener
                }
                val groups = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(SyncGroup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                }?.sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L } ?: emptyList()
                trySend(SyncGroupsUiState.Success(groups))
            }
        awaitClose { listener.remove() }
    }.catch { error ->
        val firestoreErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (error is CancellationException && firestoreErr == null) throw error
        handleFirestoreError(firestoreErr ?: error, OperationType.LIST, "groups")
        emit(SyncGroupsUiState.Error(firestoreErr?.localizedMessage ?: "Ошибка синхронизации групп"))
    }

    fun observeFolders(groupId: String): Flow<List<SyncedFolderItem>> = callbackFlow {
        val path = "groups/$groupId/folders"
        val listener = db.collection("groups")
            .document(groupId)
            .collection("folders")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(SyncedFolderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                } ?: emptyList()
                trySend(items)
            }
        awaitClose { listener.remove() }
    }.catch { error ->
        if (error is CancellationException) throw error
        handleFirestoreError(error, OperationType.LIST, "groups/$groupId/folders")
        emit(emptyList())
    }

    fun observeHistory(groupId: String): Flow<List<SyncedHistoryEntry>> = callbackFlow {
        val path = "groups/$groupId/history"
        val listener = db.collection("groups")
            .document(groupId)
            .collection("history")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(120)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(SyncedHistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrNull()
                } ?: emptyList()
                trySend(items)
            }
        awaitClose { listener.remove() }
    }.catch { error ->
        if (error is CancellationException) throw error
        handleFirestoreError(error, OperationType.LIST, "groups/$groupId/history")
        emit(emptyList())
    }

    suspend fun createGroup(rawName: String): Result<SyncGroup> = try {
        val uid = requireUid()
        val name = rawName.trim().take(60)
        if (name.isEmpty()) {
            return Result.failure(IllegalArgumentException("Введите название группы"))
        }
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val joinCode = generateJoinCode(8)
        val groupRef = db.collection("groups").document(groupId)
        val inviteRef = db.collection("groupInvites").document(joinCode)

        val groupPayload = mapOf(
            "name" to name,
            "joinCode" to joinCode,
            "ownerId" to uid,
            "memberUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        val invitePayload = mapOf(
            "groupId" to groupId,
            "groupName" to name,
            "ownerId" to uid,
            "createdAt" to FieldValue.serverTimestamp(),
        )

        db.batch()
            .set(groupRef, groupPayload)
            .set(inviteRef, invitePayload)
            .commit()
            .await()

        Result.success(
            SyncGroup(
                id = groupId,
                name = name,
                joinCode = joinCode,
                ownerId = uid,
                memberUids = listOf(uid),
            ),
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "groups")
        Result.failure(e)
    }

    suspend fun joinGroupByCode(rawCode: String): Result<String> = try {
        val uid = requireUid()
        val code = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (code.length !in 6..12) {
            return Result.failure(IllegalArgumentException("Код должен содержать от 6 до 12 символов"))
        }
        val invitePath = "groupInvites/$code"
        val inviteSnap = db.collection("groupInvites").document(code).get().await()
        if (!inviteSnap.exists()) {
            return Result.failure(IllegalArgumentException("Группа с таким кодом не найдена"))
        }
        val groupId = inviteSnap.getString("groupId").orEmpty()
        if (groupId.isBlank()) {
            return Result.failure(IllegalStateException("Некорректный код приглашения"))
        }
        val groupName = inviteSnap.getString("groupName").orEmpty().ifBlank { "Группа" }

        db.collection("groups").document(groupId)
            .update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .await()

        Result.success(groupName)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups")
        val msg = if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
            "Вы уже состоите в этой группе или группа заполнена (макс. 20 участников)"
        } else {
            e.localizedMessage ?: "Не удалось подключиться к группе"
        }
        Result.failure(IllegalStateException(msg, e))
    }

    suspend fun leaveGroup(groupId: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("groups").document(groupId)
            .update(
                mapOf(
                    "memberUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "groups/$groupId")
        Result.failure(e)
    }

    suspend fun deleteGroup(group: SyncGroup): Result<Unit> = try {
        requireUid()
        db.batch()
            .delete(db.collection("groups").document(group.id))
            .delete(db.collection("groupInvites").document(group.joinCode))
            .commit()
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "groups/${group.id}")
        Result.failure(e)
    }

    suspend fun addFolderItem(
        groupId: String,
        folderName: String,
        title: String,
        url: String,
        deviceName: String = LocalDeviceLabel.current(),
    ): Result<Unit> = try {
        val uid = requireUid()
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(url, httpsOnly = false)
            ?: return Result.failure(IllegalArgumentException("Недопустимый адрес ссылки"))
        val safeFolder = folderName.trim().take(40).ifBlank { "Общее" }
        val safeTitle = title.trim().take(160).ifBlank { safeUrl.take(160) }
        val safeDevice = deviceName.trim().take(60).ifBlank { "Android" }
        val docId = "fld_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "groups/$groupId/folders/$docId"
        val payload = mapOf(
            "groupId" to groupId,
            "folderName" to safeFolder,
            "title" to safeTitle,
            "url" to safeUrl.take(2048),
            "addedByUid" to uid,
            "deviceName" to safeDevice,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.document(path).set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "groups/$groupId/folders")
        Result.failure(e)
    }

    suspend fun deleteFolderItem(groupId: String, folderId: String): Result<Unit> = try {
        requireUid()
        db.collection("groups").document(groupId).collection("folders").document(folderId)
            .delete()
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "groups/$groupId/folders/$folderId")
        Result.failure(e)
    }

    suspend fun pushHistoryEntry(
        groupId: String,
        title: String,
        url: String,
        deviceName: String = LocalDeviceLabel.current(),
    ): Result<Unit> = try {
        val uid = requireUid()
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(url, httpsOnly = false)
            ?: return Result.success(Unit)
        val safeTitle = title.trim().take(200).ifBlank { safeUrl.take(200) }
        val safeDevice = deviceName.trim().take(60).ifBlank { "Android" }
        val docId = "his_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val payload = mapOf(
            "groupId" to groupId,
            "title" to safeTitle,
            "url" to safeUrl.take(2048),
            "authorUid" to uid,
            "deviceName" to safeDevice,
            "createdAt" to FieldValue.serverTimestamp(),
        )
        db.collection("groups").document(groupId).collection("history").document(docId)
            .set(payload)
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "groups/$groupId/history")
        Result.failure(e)
    }

    suspend fun deleteHistoryEntry(groupId: String, entryId: String): Result<Unit> = try {
        requireUid()
        db.collection("groups").document(groupId).collection("history").document(entryId)
            .delete()
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "groups/$groupId/history/$entryId")
        Result.failure(e)
    }
}
