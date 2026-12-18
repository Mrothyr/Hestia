package net.meekorah.hestia.presentation.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.ExperimentalMaterial3Api
import net.meekorah.forma.FormaDesign
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.meekorah.hestia.R
import net.meekorah.hestia.domain.label.LabelGroupSyncManager
import net.meekorah.forma.component.FormaMenuTopAppBar
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.clearFormattedNumberCache
import net.meekorah.hestia.util.phoneNormalizationEnabled
import net.meekorah.hestia.util.getAppVersion
import net.meekorah.forma.component.FormaExpressiveGroup
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaSwitchListItem
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaSelectionDialog
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.AboutScreenDestination
import com.ramcosta.composedestinations.generated.destinations.BackupRestoreScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactFilterHubScreenDestination
import com.ramcosta.composedestinations.generated.destinations.ContactManagementScreenDestination
import com.ramcosta.composedestinations.generated.destinations.TagManagementScreenDestination
import com.ramcosta.composedestinations.generated.destinations.TrashContactsScreenDestination
import com.ramcosta.composedestinations.generated.destinations.WebCommunitiesScreenDestination
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import net.meekorah.hestia.presentation.screens.contacts.ContactsViewModel
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.domain.label.LabelSource
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.util.WebCommunityDetector
import androidx.compose.material.icons.outlined.Sell

@OptIn(ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun SettingsScreen(
    navigator: DestinationsNavigator
) {
    val context = LocalContext.current
    val prefs = koinInject<PreferenceManager>()
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val listState = rememberLazyListState()
    val appInfo = remember { getAppVersion(context) }

    // Sort order: 0 = First Name, 1 = Last Name
    val sortOrder = remember(settingsState) {
        prefs.getInt(PreferenceManager.KEY_CONTACT_SORT_ORDER, 0)
    }
    // Display order: 0 = First Name First, 1 = Last Name First
    val displayOrder = remember(settingsState) {
        prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0)
    }
    val showSectionHeaders = remember(settingsState) {
        prefs.isShowContactSectionHeaders()
    }
    val showCountryCode = remember(settingsState) {
        prefs.isShowCountryCodeEnabled()
    }
    val phoneNormalization = remember(settingsState) {
        prefs.isPhoneNormalizationEnabled()
    }
    val profileSyncEnabled = remember(settingsState) {
        prefs.isOwnProfileSyncEnabled()
    }
    val showCommunityScreenName = remember(settingsState) {
        prefs.isShowCommunityScreenName()
    }
    val labelGroupSyncEnabled = remember(settingsState) {
        prefs.isLabelGroupSyncEnabled()
    }
    val syncWithoutPrefix = remember(settingsState) {
        prefs.isLabelSyncWithoutPrefix()
    }
    val socialAppsDisplayMode = remember(settingsState) {
        prefs.getSocialAppsDisplayMode()
    }
    val labelGroupSyncManager = koinInject<LabelGroupSyncManager>()
    val scope = rememberCoroutineScope()

    val startTab = remember(settingsState) {
        prefs.getDefaultStartTab()
    }

    val contacts by contactsVM.filteredContacts.collectAsState()
    val webCommunities = remember(settingsState) { WebCommunityDetector.getAllCommunities(context, prefs.getWebCommunities()) }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagsBySource = remember(contacts, providerCtx) {
        val counts = mutableMapOf<LabelSource, MutableList<String>>()
        contacts.forEach { contact ->
            labelEngine.computeLabelsForContact(contact, providerCtx).forEach { label ->
                counts.getOrPut(label.source) { mutableListOf() }.add(label.id)
            }
        }
        counts.mapValues { (_, ids) -> ids.distinct() }
    }

    var showSortOrderDialog by remember { mutableStateOf(false) }
    var showDisplayOrderDialog by remember { mutableStateOf(false) }
    var showLabelGroupCleanupDialog by remember { mutableStateOf(false) }
    var showTagSettingsDialog by remember { mutableStateOf(false) }
    var showSocialAppsDisplayDialog by remember { mutableStateOf(false) }
    var showStartTabDialog by remember { mutableStateOf(false) }

    FormaScaffold(
        topBar = {
            FormaMenuTopAppBar(
                text = stringResource(R.string.settings_title),
                onBackClick = { navigator.navigateUp() }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // ── Contact Settings ─────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_group_contact_settings),
                    icon = Icons.Outlined.Contacts
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_manage_sort_by),
                            supporting = if (sortOrder == 0) {
                                stringResource(R.string.settings_manage_sort_first_name)
                            } else {
                                stringResource(R.string.settings_manage_sort_last_name)
                            },
                            leadingIcon = Icons.AutoMirrored.Outlined.Sort,
                            onClick = { showSortOrderDialog = true }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_manage_name_format),
                            supporting = if (displayOrder == 0) {
                                stringResource(R.string.settings_manage_name_format_first_first)
                            } else {
                                stringResource(R.string.settings_manage_name_format_last_first)
                            },
                            leadingIcon = Icons.Outlined.Badge,
                            onClick = { showDisplayOrderDialog = true }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_start_tab),
                            supporting = stringResource(R.string.settings_start_tab_supporting),
                            leadingIcon = Icons.Outlined.Home,
                            trailingContent = {
                                FormaText(
                                    text = if (startTab == 0) stringResource(R.string.nav_favorites)
                                    else stringResource(R.string.nav_contacts),
                                    style = FormaDesign.typography.bodyMedium,
                                    color = FormaDesign.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = { showStartTabDialog = true }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_contact_section_headers),
                            supporting = stringResource(R.string.settings_contact_section_headers_supporting),
                            leadingIcon = Icons.AutoMirrored.Outlined.Sort,
                            checked = showSectionHeaders,
                            onCheckedChange = { prefs.setShowContactSectionHeaders(it) }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_show_country_code),
                            supporting = stringResource(R.string.settings_show_country_code_supporting),
                            leadingIcon = Icons.Outlined.Phone,
                            checked = showCountryCode,
                            onCheckedChange = { prefs.setShowCountryCodeEnabled(it) }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_phone_normalization),
                            supporting = stringResource(R.string.settings_phone_normalization_supporting),
                            leadingIcon = Icons.Outlined.Phone,
                            checked = phoneNormalization,
                            onCheckedChange = {
                                prefs.setPhoneNormalizationEnabled(it)
                                phoneNormalizationEnabled = it
                                clearFormattedNumberCache()
                            }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_own_profile_sync),
                            supporting = stringResource(R.string.settings_own_profile_sync_supporting),
                            leadingIcon = Icons.Outlined.AccountCircle,
                            checked = profileSyncEnabled,
                            onCheckedChange = {
                                prefs.setOwnProfileSyncEnabled(it)
                                if (it) contactsVM.triggerProfileSync()
                            }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_show_community_screenname),
                            supporting = stringResource(R.string.settings_show_community_screenname_supporting),
                            leadingIcon = Icons.Outlined.Forum,
                            checked = showCommunityScreenName,
                            onCheckedChange = { prefs.setShowCommunityScreenName(it) }
                        )
                    }
                    item {
                        val modeLabels = listOf(
                            stringResource(R.string.settings_social_apps_mode_all),
                            stringResource(R.string.settings_social_apps_mode_linked),
                            stringResource(R.string.settings_social_apps_mode_distinguish)
                        )
                        FormaListItem(
                            headline = stringResource(R.string.settings_social_apps_display),
                            supporting = modeLabels.getOrElse(socialAppsDisplayMode) { modeLabels[0] },
                            leadingIcon = Icons.Outlined.Apps,
                            onClick = { showSocialAppsDisplayDialog = true }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.tags_settings_title),
                            supporting = stringResource(R.string.tags_settings_filtering_supporting),
                            leadingIcon = Icons.Outlined.Sell,
                            onClick = { showTagSettingsDialog = true }
                        )
                    }
                    item {
                        FormaSwitchListItem(
                            headline = stringResource(R.string.settings_label_group_sync),
                            supporting = stringResource(R.string.settings_label_group_sync_supporting),
                            leadingIcon = Icons.AutoMirrored.Outlined.Label,
                            checked = labelGroupSyncEnabled,
                            onCheckedChange = { enabled ->
                                prefs.setLabelGroupSyncEnabled(enabled)
                                if (enabled) {
                                    scope.launch(Dispatchers.IO) {
                                        labelGroupSyncManager.performSync()
                                    }
                                } else {
                                    showLabelGroupCleanupDialog = true
                                }
                            }
                        )
                    }
                    if (labelGroupSyncEnabled) {
                        item {
                            FormaSwitchListItem(
                                headline = stringResource(R.string.settings_label_sync_no_prefix),
                                supporting = stringResource(R.string.settings_label_sync_no_prefix_supporting),
                                leadingIcon = Icons.AutoMirrored.Outlined.Label,
                                checked = syncWithoutPrefix,
                                onCheckedChange = { enabled ->
                                    prefs.setLabelSyncWithoutPrefix(enabled)
                                    scope.launch(Dispatchers.IO) {
                                        labelGroupSyncManager.resyncAfterPrefixChange()
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // ── Contact Management ───────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_group_contact_management),
                    icon = Icons.Outlined.ManageAccounts
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_contact_filters),
                            supporting = stringResource(R.string.settings_contact_filters_supporting),
                            leadingIcon = Icons.Outlined.FilterAlt,
                            onClick = { navigator.navigate(ContactFilterHubScreenDestination) }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_tag_management),
                            supporting = stringResource(R.string.settings_tag_management_supporting),
                            leadingIcon = Icons.AutoMirrored.Outlined.Label,
                            onClick = { navigator.navigate(TagManagementScreenDestination) }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_web_communities),
                            supporting = stringResource(R.string.settings_web_communities_supporting),
                            leadingIcon = Icons.Outlined.Forum,
                            onClick = { navigator.navigate(WebCommunitiesScreenDestination) }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_trash_contacts),
                            supporting = stringResource(R.string.settings_trash_contacts_supporting),
                            leadingIcon = Icons.Outlined.Delete,
                            onClick = { navigator.navigate(TrashContactsScreenDestination) }
                        )
                    }
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_contact_management_headline),
                            supporting = stringResource(R.string.settings_contact_management_supporting),
                            leadingIcon = Icons.Outlined.ManageAccounts,
                            onClick = { navigator.navigate(ContactManagementScreenDestination) }
                        )
                    }
                }
            }

            // ── Backup & Restore ─────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_group_backup_restore),
                    icon = Icons.Outlined.Backup
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.settings_backup_restore_headline),
                            supporting = stringResource(R.string.settings_backup_restore_supporting),
                            leadingIcon = Icons.Outlined.Backup,
                            onClick = { navigator.navigate(BackupRestoreScreenDestination) }
                        )
                    }
                }
            }

            // ── About ────────────────────────────────────────────────────
            item {
                FormaExpressiveGroup(
                    title = stringResource(R.string.settings_group_about),
                    icon = Icons.Outlined.Info
                ) {
                    item {
                        FormaListItem(
                            headline = stringResource(R.string.about_version),
                            supporting = "v${appInfo.first} (${appInfo.second})",
                            leadingIcon = Icons.Outlined.Info,
                            onClick = { navigator.navigate(AboutScreenDestination) }
                        )
                    }
                }
            }
        }
    }

    // ── Sort Order Dialog ────────────────────────────────────────────────
    if (showSortOrderDialog) {
        val sortOptions = listOf(
            stringResource(R.string.settings_manage_sort_first_name),
            stringResource(R.string.settings_manage_sort_last_name)
        )
        FormaSelectionDialog(
            onDismissRequest = { showSortOrderDialog = false },
            title = stringResource(R.string.settings_manage_sort_by),
            items = sortOptions,
            itemLabel = { it },
            onItemSelected = { selected ->
                val newOrder = sortOptions.indexOf(selected)
                if (newOrder >= 0) {
                    prefs.setInt(PreferenceManager.KEY_CONTACT_SORT_ORDER, newOrder)
                }
                showSortOrderDialog = false
            },
            icon = Icons.AutoMirrored.Outlined.Sort,
            isSelected = { it == sortOptions[sortOrder] }
        )
    }

    // ── Display Order Dialog ─────────────────────────────────────────────
    if (showDisplayOrderDialog) {
        val displayOptions = listOf(
            stringResource(R.string.settings_manage_name_format_first_first),
            stringResource(R.string.settings_manage_name_format_last_first)
        )
        FormaSelectionDialog(
            onDismissRequest = { showDisplayOrderDialog = false },
            title = stringResource(R.string.settings_manage_name_format),
            items = displayOptions,
            itemLabel = { it },
            onItemSelected = { selected ->
                val newOrder = displayOptions.indexOf(selected)
                if (newOrder >= 0) {
                    prefs.setInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, newOrder)
                }
                showDisplayOrderDialog = false
            },
            icon = Icons.Outlined.Badge,
            isSelected = { it == displayOptions[displayOrder] }
        )
    }

    // ── Social Apps Display Mode Dialog ─────────────────────────────────
    if (showSocialAppsDisplayDialog) {
        val modeOptions = listOf(
            stringResource(R.string.settings_social_apps_mode_all),
            stringResource(R.string.settings_social_apps_mode_linked),
            stringResource(R.string.settings_social_apps_mode_distinguish)
        )
        FormaSelectionDialog(
            onDismissRequest = { showSocialAppsDisplayDialog = false },
            title = stringResource(R.string.settings_social_apps_display),
            items = modeOptions,
            itemLabel = { it },
            onItemSelected = { selected ->
                val newMode = modeOptions.indexOf(selected)
                if (newMode >= 0) {
                    prefs.setSocialAppsDisplayMode(newMode)
                }
                showSocialAppsDisplayDialog = false
            },
            icon = Icons.Outlined.Apps,
            isSelected = { it == modeOptions[socialAppsDisplayMode] }
        )
    }

    // ── Start Tab Dialog ──────────────────────────────────────────────
    if (showStartTabDialog) {
        val tabOptions = listOf(
            stringResource(R.string.nav_favorites),
            stringResource(R.string.nav_contacts)
        )
        FormaSelectionDialog(
            onDismissRequest = { showStartTabDialog = false },
            title = stringResource(R.string.settings_start_tab),
            items = tabOptions,
            itemLabel = { it },
            onItemSelected = { selected ->
                val newTab = tabOptions.indexOf(selected)
                if (newTab >= 0) {
                    prefs.setDefaultStartTab(newTab)
                }
                showStartTabDialog = false
            },
            icon = Icons.Outlined.Home,
            isSelected = { it == tabOptions[startTab] }
        )
    }

    // ── Tag Settings Dialog ────────────────────────────────────────────
    if (showTagSettingsDialog) {
        TagSettingsDialog(
            prefs = prefs,
            tagsBySource = tagsBySource,
            onDismiss = { showTagSettingsDialog = false }
        )
    }

    // ── Label Group Cleanup Dialog ───────────────────────────────────────
    if (showLabelGroupCleanupDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showLabelGroupCleanupDialog = false },
            onConfirm = {
                showLabelGroupCleanupDialog = false
                scope.launch(Dispatchers.IO) {
                    labelGroupSyncManager.removeAllHestiaGroups()
                }
            },
            title = stringResource(R.string.label_group_cleanup_title),
            message = stringResource(R.string.label_group_cleanup_message),
            confirmLabel = stringResource(R.string.label_group_cleanup_confirm),
            dismissLabel = stringResource(R.string.label_group_cleanup_dismiss)
        )
    }
}
