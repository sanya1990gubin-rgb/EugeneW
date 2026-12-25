package com.example.core.sync

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ui.FrostedOverlayDialog
import com.example.ui.theme.EwShapes
import kotlinx.coroutines.launch

@Composable
fun GroupsSyncDialog(
    visible: Boolean,
    authState: SyncAuthState,
    repository: GroupSyncRepository,
    activeGroupId: String?,
    currentTabTitle: String,
    currentTabUrl: String,
    autoSyncHistory: Boolean,
    onAutoSyncHistoryChange: (Boolean) -> Unit,
    onSelectActiveGroup: (String?) -> Unit,
    onAuthStateChanged: (SyncAuthState) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    backdropSnapshot: ImageBitmap? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible, authState) {
        if (visible && authState is SyncAuthState.SignedOut) {
            val auto = SyncAuthHelper.attemptAutoSignIn(context)
            if (auto is SyncAuthState.SignedIn) {
                onAuthStateChanged(auto)
            }
        }
    }

    FrostedOverlayDialog(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 560.dp,
        cornerRadius = 28.dp,
        backdropSnapshot = backdropSnapshot,
        testTag = "groups_sync_dialog",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(16.dp),
        ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.groups_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = LocalDeviceLabel.current(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (authState is SyncAuthState.SignedIn) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    SyncAuthHelper.signOut(context)
                                    onSelectActiveGroup(null)
                                    onAuthStateChanged(SyncAuthState.SignedOut)
                                }
                            },
                            modifier = Modifier.testTag("groups_sign_out_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.groups_sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("groups_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (authState) {
                    is SyncAuthState.SignedOut -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.groups_signin_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (authError != null) {
                                Text(
                                    text = authError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Button(
                                onClick = {
                                    if (!isSigningIn) {
                                        isSigningIn = true
                                        authError = null
                                        scope.launch {
                                            val result = SyncAuthHelper.signInWithGoogle(context)
                                            isSigningIn = false
                                            result.onSuccess { onAuthStateChanged(it) }
                                                .onFailure { authError = it.localizedMessage ?: "Ошибка входа" }
                                        }
                                    }
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("groups_google_signin_button"),
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text(text = stringResource(R.string.groups_signin_google))
                                }
                            }
                        }
                    }

                    is SyncAuthState.SignedIn -> {
                        key(authState.uid) {
                            SignedInGroupsContent(
                                uid = authState.uid,
                                repository = repository,
                                activeGroupId = activeGroupId,
                                currentTabTitle = currentTabTitle,
                                currentTabUrl = currentTabUrl,
                                autoSyncHistory = autoSyncHistory,
                                onAutoSyncHistoryChange = onAutoSyncHistoryChange,
                                onSelectActiveGroup = onSelectActiveGroup,
                                onOpenUrl = { url ->
                                    onOpenUrl(url)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

@Composable
private fun SignedInGroupsContent(
    uid: String,
    repository: GroupSyncRepository,
    activeGroupId: String?,
    currentTabTitle: String,
    currentTabUrl: String,
    autoSyncHistory: Boolean,
    onAutoSyncHistoryChange: (Boolean) -> Unit,
    onSelectActiveGroup: (String?) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val groupsFlow = remember(uid) { repository.observeMyGroups(uid) }
    val groupsState by groupsFlow.collectAsState(initial = SyncGroupsUiState.Loading)

    var showCreateForm by remember { mutableStateOf(false) }
    var showJoinForm by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var folderNameInput by remember { mutableStateOf("Общее") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var activeTabIndex by remember { mutableIntStateOf(0) } // 0 = History, 1 = Folders

    val groups = (groupsState as? SyncGroupsUiState.Success)?.groups.orEmpty()
    val selectedGroup = groups.firstOrNull { it.id == activeGroupId } ?: groups.firstOrNull()

    LaunchedEffect(selectedGroup?.id, activeGroupId) {
        if (selectedGroup != null && activeGroupId != selectedGroup.id) {
            onSelectActiveGroup(selectedGroup.id)
        } else if (groupsState is SyncGroupsUiState.Success && selectedGroup == null && activeGroupId != null) {
            onSelectActiveGroup(null)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Quick create / join action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    showCreateForm = !showCreateForm
                    showJoinForm = false
                    statusMessage = null
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("groups_create_toggle"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.groups_create), maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    showJoinForm = !showJoinForm
                    showCreateForm = false
                    statusMessage = null
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("groups_join_toggle"),
            ) {
                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.groups_join), maxLines = 1)
            }
        }

        if (showCreateForm) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newGroupName,
                    onValueChange = { newGroupName = it.take(60) },
                    label = { Text(stringResource(R.string.groups_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("groups_name_input"),
                )
                Button(
                    onClick = {
                        if (!isBusy && newGroupName.isNotBlank()) {
                            isBusy = true
                            scope.launch {
                                val res = repository.createGroup(newGroupName)
                                isBusy = false
                                res.onSuccess { group ->
                                    newGroupName = ""
                                    showCreateForm = false
                                    onSelectActiveGroup(group.id)
                                    statusMessage = "Группа создана · ключ: ${group.joinCode}"
                                }.onFailure { err ->
                                    statusMessage = err.localizedMessage ?: "Ошибка создания"
                                }
                            }
                        }
                    },
                    enabled = !isBusy && newGroupName.isNotBlank(),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("groups_create_confirm"),
                ) {
                    Text(stringResource(R.string.groups_create_action))
                }
            }
        }

        if (showJoinForm) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = joinCodeInput,
                    onValueChange = { joinCodeInput = it.uppercase().take(12) },
                    label = { Text(stringResource(R.string.groups_code_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("groups_code_input"),
                )
                Button(
                    onClick = {
                        if (!isBusy && joinCodeInput.isNotBlank()) {
                            isBusy = true
                            scope.launch {
                                val res = repository.joinGroupByCode(joinCodeInput)
                                isBusy = false
                                res.onSuccess { groupName ->
                                    joinCodeInput = ""
                                    showJoinForm = false
                                    statusMessage = "Подключено к группе «$groupName»"
                                }.onFailure { err ->
                                    statusMessage = err.localizedMessage ?: "Не удалось войти"
                                }
                            }
                        }
                    },
                    enabled = !isBusy && joinCodeInput.isNotBlank(),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("groups_join_confirm"),
                ) {
                    Text(stringResource(R.string.groups_join_action))
                }
            }
        }

        if (statusMessage != null) {
            Text(
                text = statusMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        when (val s = groupsState) {
            is SyncGroupsUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            is SyncGroupsUiState.Error -> {
                Text(
                    text = s.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            is SyncGroupsUiState.Success -> {
                if (groups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.groups_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    // Horizontal group selector pills
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                    ) {
                        items(groups, key = { it.id }) { group ->
                            val isSelected = group.id == selectedGroup?.id
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(EwShapes.Pill)
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        },
                                    )
                                    .clickable { onSelectActiveGroup(group.id) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${group.name} (${group.memberUids.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (selectedGroup != null) {
                        // Active group invite code card + auto sync switch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.groups_invite_code_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = selectedGroup.joinCode,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("group_code", selectedGroup.joinCode))
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.groups_code_copied),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                                modifier = Modifier.testTag("groups_copy_code_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.groups_copy_code),
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val isOwner = selectedGroup.ownerId == uid
                                        val res = if (isOwner) {
                                            repository.deleteGroup(selectedGroup)
                                        } else {
                                            repository.leaveGroup(selectedGroup.id)
                                        }
                                        res.onSuccess {
                                            onSelectActiveGroup(null)
                                            statusMessage = if (isOwner) "Группа удалена" else "Вы вышли из группы"
                                        }.onFailure {
                                            statusMessage = it.localizedMessage ?: "Ошибка"
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("groups_leave_or_delete_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = if (selectedGroup.ownerId == uid) "Удалить группу" else "Выйти",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.groups_auto_sync_history),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Switch(
                                checked = autoSyncHistory,
                                onCheckedChange = onAutoSyncHistoryChange,
                                modifier = Modifier.testTag("groups_auto_sync_switch"),
                            )
                        }

                        // Sub-tabs: History (with device name) / Folders
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GroupSubTabChip(
                                icon = Icons.Rounded.History,
                                label = stringResource(R.string.history_title),
                                selected = activeTabIndex == 0,
                                onClick = { activeTabIndex = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("groups_tab_history"),
                            )
                            GroupSubTabChip(
                                icon = Icons.Rounded.Folder,
                                label = stringResource(R.string.groups_folders_tab),
                                selected = activeTabIndex == 1,
                                onClick = { activeTabIndex = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("groups_tab_folders"),
                            )
                        }

                        val historyFlow = remember(selectedGroup.id) { repository.observeHistory(selectedGroup.id) }
                        val foldersFlow = remember(selectedGroup.id) { repository.observeFolders(selectedGroup.id) }
                        val syncedHistory by historyFlow.collectAsState(initial = emptyList())
                        val syncedFolders by foldersFlow.collectAsState(initial = emptyList())

                        AnimatedContent(
                            targetState = activeTabIndex,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "group_content_tab",
                        ) { tabIdx ->
                            if (tabIdx == 0) {
                                // Synced History with device name badge on every item
                                if (syncedHistory.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.empty_history),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 18.dp, horizontal = 8.dp),
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 260.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        items(syncedHistory, key = { it.id }) { entry ->
                                            val canDelete = entry.authorUid == uid || selectedGroup.ownerId == uid
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                                    .clickable { onOpenUrl(entry.url) }
                                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Language,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = entry.title.ifBlank { entry.url },
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        Text(
                                                            text = entry.url.removePrefix("https://").removePrefix("http://").substringBefore('/'),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false),
                                                        )
                                                        DeviceNameBadge(deviceName = entry.deviceName)
                                                    }
                                                }
                                                if (canDelete) {
                                                    IconButton(
                                                        onClick = {
                                                            scope.launch {
                                                                repository.deleteHistoryEntry(selectedGroup.id, entry.id)
                                                            }
                                                        },
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = stringResource(R.string.clear_cd),
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Synced Folders
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (currentTabUrl.isNotBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedTextField(
                                                value = folderNameInput,
                                                onValueChange = { folderNameInput = it.take(40) },
                                                label = { Text(stringResource(R.string.groups_folder_hint)) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val res = repository.addFolderItem(
                                                            groupId = selectedGroup.id,
                                                            folderName = folderNameInput,
                                                            title = currentTabTitle,
                                                            url = currentTabUrl,
                                                        )
                                                        statusMessage = if (res.isSuccess) {
                                                            "Сохранено в папку «${folderNameInput.ifBlank { "Общее" }}»"
                                                        } else {
                                                            res.exceptionOrNull()?.localizedMessage ?: "Ошибка"
                                                        }
                                                    }
                                                },
                                                modifier = Modifier
                                                    .height(50.dp)
                                                    .testTag("groups_save_current_to_folder"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.BookmarkAdd,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                    if (syncedFolders.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.groups_folders_empty),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                        )
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 220.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            items(syncedFolders, key = { it.id }) { item ->
                                                val canDelete = item.addedByUid == uid || selectedGroup.ownerId == uid
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                                        .clickable { onOpenUrl(item.url) }
                                                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Folder,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = item.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        ) {
                                                            Text(
                                                                text = item.folderName,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                                color = MaterialTheme.colorScheme.primary,
                                                                maxLines = 1,
                                                            )
                                                            DeviceNameBadge(deviceName = item.deviceName)
                                                        }
                                                    }
                                                    if (canDelete) {
                                                        IconButton(
                                                            onClick = {
                                                                scope.launch {
                                                                    repository.deleteFolderItem(selectedGroup.id, item.id)
                                                                }
                                                            },
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DeleteOutline,
                                                                contentDescription = stringResource(R.string.clear_cd),
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSubTabChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(EwShapes.Pill)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
fun DeviceNameBadge(
    deviceName: String,
    modifier: Modifier = Modifier,
) {
    if (deviceName.isBlank()) return
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Smartphone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = deviceName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
