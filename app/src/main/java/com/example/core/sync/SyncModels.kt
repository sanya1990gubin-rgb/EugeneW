package com.example.core.sync

import android.os.Build
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SyncGroup(
    @DocumentId val id: String = "",
    val name: String = "",
    val joinCode: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupInvite(
    @DocumentId val joinCode: String = "",
    val groupId: String = "",
    val groupName: String = "",
    val ownerId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SyncedFolderItem(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val folderName: String = "Общее",
    val title: String = "",
    val url: String = "",
    val addedByUid: String = "",
    val deviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SyncedHistoryEntry(
    @DocumentId val id: String = "",
    val groupId: String = "",
    val title: String = "",
    val url: String = "",
    val authorUid: String = "",
    val deviceName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

object LocalDeviceLabel {
    fun current(): String {
        val model = Build.MODEL?.trim().orEmpty()
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val raw = when {
            model.isBlank() && manufacturer.isBlank() -> "Android"
            model.startsWith(manufacturer, ignoreCase = true) -> model
            manufacturer.isBlank() -> model
            else -> "$manufacturer $model"
        }
        return raw.replace(Regex("\\s+"), " ").take(60).ifBlank { "Android" }
    }
}

sealed interface SyncAuthState {
    data object SignedOut : SyncAuthState
    data class SignedIn(
        val uid: String,
        val displayName: String,
        val email: String,
    ) : SyncAuthState
}
