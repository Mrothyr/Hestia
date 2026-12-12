package net.meekorah.hestia.presentation.screens.settings

import android.accounts.AccountManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.label.LabelSource
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.domain.label.SyntheticLabel
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.domain.repository.ContactsRepository
import net.meekorah.hestia.presentation.components.MenuTopAppBar
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.TagOverride
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDialogAction
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaFloatingActionButton
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSelectionDialog
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel

private data class TagItem(
    val id: String,
    val displayName: String,
    val originalName: String,
    val source: LabelSource,
    val count: Int,
    val hidden: Boolean,
    val groupId: Long? = null,
    val accountName: String? = null,
    val accountType: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun TagManagementScreen(navigator: DestinationsNavigator) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val contactsRepo = koinInject<ContactsRepository>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val settingsState by prefs.settingsChanged.collectAsState()
    val contacts by contactsVM.filteredContacts.collectAsState()
    val webCommunities = remember(settingsState) { prefs.getWebCommunities() }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagOverrides = remember(settingsState) { prefs.getTagOverrides() }

    // Compute all labels (without overrides, so we see originals for management)
    val allLabelsMap = remember(contacts, providerCtx) {
        labelEngine.computeAllLabels(contacts, providerCtx)
    }

    // Get all Android groups for group-specific info
    val allGroups = remember(contacts, settingsState) {
        try { contactsRepo.getAllGroups() } catch (_: Exception) { emptyList() }
    }
    val groupInfoByTitle = remember(allGroups) {
        allGroups.associateBy { it.title }
    }

    // Build tag items grouped by source
    val tagItems = remember(allLabelsMap, tagOverrides, allGroups) {
        val tagCounts = mutableMapOf<String, Pair<SyntheticLabel, Int>>()
        for ((_, labels) in allLabelsMap) {
            for (label in labels) {
                val existing = tagCounts[label.id]
                tagCounts[label.id] = Pair(label, (existing?.second ?: 0) + 1)
            }
        }

        tagCounts.entries.map { (id, pair) ->
            val (label, count) = pair
            val override = tagOverrides[id]
            val groupInfo = if (label.source == LabelSource.GROUP) {
                groupInfoByTitle[label.displayName]
            } else null

            TagItem(
                id = id,
                displayName = override?.displayName ?: label.displayName,
                originalName = label.displayName,
                source = label.source,
                count = count,
                hidden = override?.hidden == true,
                groupId = groupInfo?.id,
                accountName = groupInfo?.accountName,
                accountType = groupInfo?.accountType
            )
        }.sortedWith(compareBy({ it.source.ordinal }, { it.displayName.lowercase() }))
    }

    val tagsBySource = remember(tagItems) {
        tagItems.groupBy { it.source }
    }

    // Dialog states
    var renameTarget by remember { mutableStateOf<TagItem?>(null) }
    var deleteTarget by remember { mutableStateOf<TagItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            MenuTopAppBar(
                text = stringResource(R.string.tags_title),
                navigator = navigator
            )
        },
        floatingActionButton = {
            FormaFloatingActionButton(
                onClick = { showCreateDialog = true }
            ) {
                Icon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.tags_create_title)
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { padding ->
        if (tagItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.tags_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.tags_empty_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val sourceOrder = listOf(
                    LabelSource.GROUP to R.string.tags_section_groups,
                    LabelSource.MESSENGER to R.string.tags_section_messenger,
                    LabelSource.COMMUNITY to R.string.tags_section_community,
                    LabelSource.CITY to R.string.tags_section_city,
                    LabelSource.COUNTRY to R.string.tags_section_country,
                    LabelSource.ORGANIZATION to R.string.tags_section_organization,
                    LabelSource.ACCOUNT to R.string.tags_section_account
                )

                for ((source, titleRes) in sourceOrder) {
                    val items = tagsBySource[source] ?: continue
                    item(key = "section_$source") {
                        FormaExpressiveGroup(
                            title = stringResource(titleRes),
                            icon = iconForSource(source)
                        ) {
                            for (tag in items) {
                                item {
                                    TagRow(
                                        tag = tag,
                                        onRename = { renameTarget = tag },
                                        onToggleHidden = {
                                            val current = prefs.getTagOverrides().toMutableMap()
                                            val existing = current[tag.id] ?: TagOverride()
                                            current[tag.id] = existing.copy(hidden = !tag.hidden)
                                            prefs.setTagOverrides(current)
                                        },
                                        onDelete = if (tag.source == LabelSource.GROUP && tag.groupId != null) {
                                            { deleteTarget = tag }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Rename Dialog ───────────────────────────────────────────────────
    renameTarget?.let { tag ->
        var newName by remember(tag) { mutableStateOf(tag.displayName) }
        FormaDialog(
            onDismissRequest = { renameTarget = null },
            title = stringResource(R.string.tags_rename_title),
            icon = Icons.Outlined.Edit,
            confirmAction = FormaDialogAction(
                label = stringResource(R.string.action_save),
                onClick = {
                    if (newName.isNotBlank() && newName != tag.originalName) {
                        prefs.setTagOverride(tag.id, TagOverride(displayName = newName, hidden = tag.hidden))
                    } else if (newName == tag.originalName) {
                        // Reset to original — remove display override
                        val current = prefs.getTagOverrides().toMutableMap()
                        val existing = current[tag.id]
                        if (existing != null) {
                            current[tag.id] = existing.copy(displayName = null)
                            prefs.setTagOverrides(current)
                        }
                    }
                    renameTarget = null
                }
            ),
            dismissAction = FormaDialogAction(
                label = stringResource(R.string.action_cancel),
                onClick = { renameTarget = null }
            )
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text(stringResource(R.string.tags_create_name_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
        }
    }

    // ── Delete Dialog ───────────────────────────────────────────────────
    deleteTarget?.let { tag ->
        FormaConfirmationDialog(
            onDismissRequest = { deleteTarget = null },
            onConfirm = {
                val groupId = tag.groupId
                if (groupId != null) {
                    scope.launch(Dispatchers.IO) {
                        contactsRepo.deleteGroup(groupId)
                        // Also remove any override
                        val current = prefs.getTagOverrides().toMutableMap()
                        current.remove(tag.id)
                        prefs.setTagOverrides(current)
                    }
                }
                deleteTarget = null
            },
            title = stringResource(R.string.tags_delete_title),
            message = stringResource(R.string.tags_delete_message, tag.originalName),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true
        )
    }

    // ── Create Group Dialog ─────────────────────────────────────────────
    if (showCreateDialog) {
        val accounts = remember {
            try {
                AccountManager.get(context).accounts
                    .filter { account ->
                        val type = account.type.lowercase()
                        !type.contains("sim") && !type.contains("uicc") &&
                            !type.contains("ldap") && !type.contains("directory")
                    }
                    .map { it.name to it.type }
                    .distinct()
            } catch (_: Exception) {
                emptyList()
            }
        }

        if (accounts.size <= 1) {
            // Single account or none — go straight to name input
            var newName by remember { mutableStateOf("") }
            val account = accounts.firstOrNull()
            FormaDialog(
                onDismissRequest = { showCreateDialog = false },
                title = stringResource(R.string.tags_create_title),
                icon = Icons.Outlined.Add,
                confirmAction = FormaDialogAction(
                    label = stringResource(R.string.action_save),
                    onClick = {
                        if (newName.isNotBlank() && account != null) {
                            scope.launch(Dispatchers.IO) {
                                contactsRepo.createGroup(account.first, account.second, newName.trim())
                            }
                        }
                        showCreateDialog = false
                    }
                ),
                dismissAction = FormaDialogAction(
                    label = stringResource(R.string.action_cancel),
                    onClick = { showCreateDialog = false }
                )
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.tags_create_name_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
        } else {
            // Multiple accounts — pick account first
            var selectedAccount by remember { mutableStateOf<Pair<String, String>?>(null) }
            var newName by remember { mutableStateOf("") }

            if (selectedAccount == null) {
                FormaSelectionDialog(
                    onDismissRequest = { showCreateDialog = false },
                    title = stringResource(R.string.tags_create_account_title),
                    items = accounts,
                    itemLabel = { it.first },
                    itemSupporting = { it.second },
                    onItemSelected = { selectedAccount = it },
                    icon = Icons.Outlined.ManageAccounts,
                    dismissLabel = stringResource(R.string.action_cancel)
                )
            } else {
                FormaDialog(
                    onDismissRequest = { showCreateDialog = false },
                    title = stringResource(R.string.tags_create_title),
                    icon = Icons.Outlined.Add,
                    confirmAction = FormaDialogAction(
                        label = stringResource(R.string.action_save),
                        onClick = {
                            val acc = selectedAccount
                            if (newName.isNotBlank() && acc != null) {
                                scope.launch(Dispatchers.IO) {
                                    contactsRepo.createGroup(acc.first, acc.second, newName.trim())
                                }
                            }
                            showCreateDialog = false
                        }
                    ),
                    dismissAction = FormaDialogAction(
                        label = stringResource(R.string.action_cancel),
                        onClick = { showCreateDialog = false }
                    )
                ) {
                    Text(
                        text = selectedAccount?.first ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.tags_create_name_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TagRow(
    tag: TagItem,
    onRename: () -> Unit,
    onToggleHidden: () -> Unit,
    onDelete: (() -> Unit)?
) {
    var showMenu by remember { mutableStateOf(false) }
    val hiddenLabel = if (tag.hidden) stringResource(R.string.tags_hidden) else null

    FormaListItem(
        headline = tag.displayName,
        supporting = buildString {
            append("${tag.count}")
            if (tag.accountName != null) {
                append(" · ${tag.accountName}")
            }
            if (hiddenLabel != null) {
                append(" · $hiddenLabel")
            }
        },
        leadingIcon = iconForSource(tag.source),
        trailingContent = {
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.content_desc_more_actions)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tags_action_rename)) },
                        onClick = {
                            showMenu = false
                            onRename()
                        },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (tag.hidden) stringResource(R.string.tags_action_show)
                                else stringResource(R.string.tags_action_hide)
                            )
                        },
                        onClick = {
                            showMenu = false
                            onToggleHidden()
                        },
                        leadingIcon = {
                            Icon(
                                if (tag.hidden) Icons.Outlined.Visibility
                                else Icons.Outlined.VisibilityOff,
                                contentDescription = null
                            )
                        }
                    )
                    if (onDelete != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.tags_action_delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                showMenu = false
                                onDelete()
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        )
                    }
                }
            }
        },
        onClick = { showMenu = true }
    )
}

private fun iconForSource(source: LabelSource): ImageVector = when (source) {
    LabelSource.GROUP -> Icons.Outlined.Groups
    LabelSource.MESSENGER -> Icons.AutoMirrored.Outlined.Chat
    LabelSource.COMMUNITY -> Icons.Outlined.Forum
    LabelSource.CITY -> Icons.Outlined.LocationCity
    LabelSource.COUNTRY -> Icons.Outlined.Public
    LabelSource.ORGANIZATION -> Icons.Outlined.Business
    LabelSource.ACCOUNT -> Icons.Outlined.ManageAccounts
}
