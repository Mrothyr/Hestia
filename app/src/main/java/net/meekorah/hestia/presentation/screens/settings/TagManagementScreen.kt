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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import net.meekorah.forma.component.FormaDropdownMenu
import net.meekorah.forma.component.FormaDropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaText
import net.meekorah.forma.component.FormaTextField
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
import net.meekorah.hestia.domain.label.SourceFilterMode
import net.meekorah.hestia.domain.label.SyntheticLabel
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.domain.repository.ContactsRepository
import net.meekorah.forma.component.FormaMenuTopAppBar
import net.meekorah.forma.component.FormaTopAppBar
import net.meekorah.forma.component.FormaSurface
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.WebCommunityDetector
import net.meekorah.hestia.util.TagOverride
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDialogAction
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaFloatingActionButton
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSegmentedOptionRow
import net.meekorah.forma.component.FormaSelectionDialog
import net.meekorah.forma.component.FormaSwitchListItem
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
    val webCommunities = remember(settingsState) { WebCommunityDetector.getAllCommunities(context, prefs.getWebCommunities()) }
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

    val sourceFilterModes = remember(settingsState) { prefs.getSourceFilterModes() }
    val tagFilteringEnabled = remember(settingsState) { prefs.isTagFilteringEnabled() }

    // Dialog states
    var renameTarget by remember { mutableStateOf<TagItem?>(null) }
    var deleteTarget by remember { mutableStateOf<TagItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    FormaScaffold(
        topBar = {
            FormaTopAppBar(
                titleContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FormaText(
                            text = stringResource(R.string.tags_title),
                            fontWeight = FontWeight.Bold,
                            style = FormaDesign.typography.titleLarge,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        if (tagItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            FormaSurface(
                                shape = RoundedCornerShape(50),
                                color = FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            ) {
                                FormaText(
                                    text = if (tagItems.size == 1) stringResource(R.string.tags_one_pill)
                                        else stringResource(R.string.tags_count_pill, tagItems.size),
                                    style = FormaDesign.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FormaDesign.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                },
                onBack = { navigator.navigateUp() },
                actions = {
                    FormaIconButton(
                        onClick = { showSettingsDialog = true },
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.tags_settings_title)
                    )
                }
            )
        },
        floatingActionButton = {
            FormaFloatingActionButton(
                onClick = { showCreateDialog = true }
            ) {
                FormaIcon(
                    Icons.Outlined.Add,
                    contentDescription = stringResource(R.string.tags_create_title)
                )
            }
        }
    ) { padding ->
        if (tagItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FormaText(
                        text = stringResource(R.string.tags_empty_title),
                        style = FormaDesign.typography.titleMedium,
                        color = FormaDesign.colorScheme.onSurfaceVariant
                    )
                    FormaText(
                        text = stringResource(R.string.tags_empty_description),
                        style = FormaDesign.typography.bodyMedium,
                        color = FormaDesign.colorScheme.onSurfaceVariant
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
                // Only show user-created groups — synthetic tags are system-generated
                // and cannot be meaningfully edited or deleted
                val sourceOrder = listOf(
                    LabelSource.GROUP to R.string.tags_section_groups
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

    // ── Settings Dialog ────────────────────────────────────────────────
    if (showSettingsDialog) {
        TagSettingsDialog(
            prefs = prefs,
            tagsBySource = tagsBySource,
            onDismiss = { showSettingsDialog = false }
        )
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
            FormaTextField(
                value = newName,
                onValueChange = { newName = it },
                label = stringResource(R.string.tags_create_name_hint),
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
                FormaTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = stringResource(R.string.tags_create_name_hint),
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
                    FormaText(
                        text = selectedAccount?.first ?: "",
                        style = FormaDesign.typography.bodySmall,
                        color = FormaDesign.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    FormaTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = stringResource(R.string.tags_create_name_hint),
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
                FormaIconButton(
                    onClick = { showMenu = true },
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.content_desc_more_actions)
                )
                FormaDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    FormaDropdownMenuItem(
                        text = { FormaText(stringResource(R.string.tags_action_rename)) },
                        onClick = {
                            showMenu = false
                            onRename()
                        },
                        leadingIcon = { FormaIcon(Icons.Outlined.Edit, contentDescription = null) }
                    )
                    FormaDropdownMenuItem(
                        text = {
                            FormaText(
                                if (tag.hidden) stringResource(R.string.tags_action_show)
                                else stringResource(R.string.tags_action_hide)
                            )
                        },
                        onClick = {
                            showMenu = false
                            onToggleHidden()
                        },
                        leadingIcon = {
                            FormaIcon(
                                if (tag.hidden) Icons.Outlined.Visibility
                                else Icons.Outlined.VisibilityOff,
                                contentDescription = null
                            )
                        }
                    )
                    if (onDelete != null) {
                        FormaDropdownMenuItem(
                            text = { FormaText(stringResource(R.string.tags_action_delete)) },
                            onClick = {
                                showMenu = false
                                onDelete()
                            },
                            leadingIcon = { FormaIcon(Icons.Outlined.Delete, contentDescription = null) },
                            destructive = true
                        )
                    }
                }
            }
        },
        onClick = { showMenu = true }
    )
}

@Composable
fun TagSettingsDialog(
    prefs: PreferenceManager,
    tagsBySource: Map<LabelSource, List<Any>>,
    onDismiss: () -> Unit
) {
    val settingsState by prefs.settingsChanged.collectAsState()
    var localFilterEnabled by remember { mutableStateOf(prefs.isTagFilteringEnabled()) }
    var localModes by remember { mutableStateOf(prefs.getSourceFilterModes()) }

    FormaDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.tags_settings_title),
        icon = Icons.Outlined.Settings,
        confirmAction = FormaDialogAction(
            label = stringResource(R.string.action_save),
            onClick = {
                prefs.setTagFilteringEnabled(localFilterEnabled)
                prefs.setSourceFilterModes(localModes)
                onDismiss()
            }
        ),
        dismissAction = FormaDialogAction(
            label = stringResource(R.string.action_cancel),
            onClick = onDismiss
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormaSwitchListItem(
                headline = stringResource(R.string.tags_settings_filtering),
                supporting = stringResource(R.string.tags_settings_filtering_supporting),
                checked = localFilterEnabled,
                onCheckedChange = { localFilterEnabled = it }
            )

            if (localFilterEnabled) {
                FormaText(
                    text = stringResource(R.string.tags_settings_source_modes),
                    style = FormaDesign.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
                val modeOptions = listOf(
                    stringResource(R.string.tags_settings_mode_off) to SourceFilterMode.OFF.ordinal,
                    stringResource(R.string.tags_settings_mode_and) to SourceFilterMode.AND.ordinal,
                    stringResource(R.string.tags_settings_mode_or) to SourceFilterMode.OR.ordinal,
                    stringResource(R.string.tags_settings_mode_exclusive) to SourceFilterMode.EXCLUSIVE.ordinal
                )
                for (source in LabelSource.entries) {
                    if (tagsBySource[source].isNullOrEmpty()) continue
                    val currentMode = localModes[source] ?: SourceFilterMode.OR
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        FormaText(
                            text = sourceDisplayName(source),
                            style = FormaDesign.typography.labelMedium,
                            color = FormaDesign.colorScheme.onSurfaceVariant
                        )
                        FormaSegmentedOptionRow(
                            options = modeOptions,
                            selectedValue = currentMode.ordinal,
                            onValueChange = { ordinal ->
                                val mode = SourceFilterMode.entries[ordinal]
                                localModes = localModes.toMutableMap().also { it[source] = mode }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun sourceDisplayName(source: LabelSource): String = when (source) {
    LabelSource.GROUP -> stringResource(R.string.tags_section_groups)
    LabelSource.MESSENGER -> stringResource(R.string.tags_section_messenger)
    LabelSource.COMMUNITY -> stringResource(R.string.tags_section_community)
    LabelSource.CITY -> stringResource(R.string.tags_section_city)
    LabelSource.COUNTRY -> stringResource(R.string.tags_section_country)
    LabelSource.ORGANIZATION -> stringResource(R.string.tags_section_organization)
    LabelSource.ACCOUNT -> stringResource(R.string.tags_section_account)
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
