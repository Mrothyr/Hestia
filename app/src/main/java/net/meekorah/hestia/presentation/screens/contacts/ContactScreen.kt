package net.meekorah.hestia.presentation.screens.contacts

import net.meekorah.forma.FormaDesign
import net.meekorah.forma.LocalCardRoundness
import net.meekorah.forma.shape.formaCornerDp

import androidx.compose.material.icons.outlined.MergeType
import net.meekorah.forma.component.FormaCircleBadge
import net.meekorah.hestia.data.shadow.ConnectorRegistry
import androidx.compose.material.icons.outlined.Shield
import net.meekorah.forma.component.FormaIcon
import net.meekorah.forma.component.FormaFloatingActionButton
import net.meekorah.forma.component.FormaScaffold
import net.meekorah.forma.component.FormaSurface
import net.meekorah.forma.component.FormaText

import android.Manifest
import android.accounts.Account
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import net.meekorah.hestia.domain.model.Contact
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.meekorah.forma.component.FormaAvatar
import net.meekorah.forma.component.FormaIconButton
import net.meekorah.forma.component.FormaTonalIconButton
import net.meekorah.forma.component.FormaIconButton
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import net.meekorah.hestia.R
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.presentation.components.AZListScroll
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDialogAction
import net.meekorah.forma.component.FormaDropdownMenu
import net.meekorah.forma.component.FormaDropdownMenuItem
import net.meekorah.forma.component.FormaFullScreenLoadingIndicator
import net.meekorah.forma.component.FormaPullToRefreshIndicator
import net.meekorah.forma.component.FormaScrollToTopButton
import net.meekorah.forma.component.LocalScrollToTopBottomPadding
import net.meekorah.hestia.presentation.components.LocalHestiaAvatarStyle
import net.meekorah.hestia.presentation.components.MeCard
import net.meekorah.hestia.presentation.components.rememberHestiaAvatarStyle
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.generated.destinations.*
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinActivityViewModel
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import net.meekorah.hestia.domain.label.LabelSource
import net.meekorah.hestia.domain.label.SourceFilterMode
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.util.WebCommunityDetector
import net.meekorah.hestia.domain.label.SyntheticLabel
import net.meekorah.hestia.util.TagOverride
import net.meekorah.forma.component.FormaFilterChip
import net.meekorah.forma.component.FormaListItem
import net.meekorah.forma.component.FormaActionButton
import net.meekorah.forma.component.FormaActionButtonStyle

private data class ContactTag(
    val id: String,
    val displayName: String,
    val count: Int,
    val source: LabelSource = LabelSource.GROUP
)

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Destination<RootGraph>
@Composable
fun ContactScreen(navigator: DestinationsNavigator) {
    ContactScreenContent(navigator)
}

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ContactScreenContent(
    navigator: DestinationsNavigator,
    onSelectionStateChange: ((Boolean, (@Composable () -> Unit)?) -> Unit)? = null,
    bypassFilters: Boolean = false,
    onDismissBypass: () -> Unit = {},
    onDisplayedCountChange: ((Int) -> Unit)? = null,
    onTopBarActionsChange: ((@Composable () -> Unit)?) -> Unit = {}
) {
    val permState = rememberMultiplePermissionsState(
        listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS
        )
    )
    val prefs = koinInject<PreferenceManager>()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val contactsVM: ContactsViewModel = koinActivityViewModel()

    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var query by rememberSaveable { mutableStateOf("") }
    var viewMode by rememberSaveable { mutableIntStateOf(if (prefs.getContactsViewMode() >= 2) 1 else 0) }
    var sortMode by rememberSaveable { mutableIntStateOf(prefs.getInt("contacts_sort_mode", 0)) }
    var sortAscending by rememberSaveable { mutableStateOf(prefs.getBoolean("contacts_sort_ascending", true)) }
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val context = LocalContext.current
    val webCommunities = remember(settingsState) { WebCommunityDetector.getAllCommunities(context, prefs.getWebCommunities()) }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagFilteringEnabled = remember(settingsState) { prefs.isTagFilteringEnabled() }
    val tagOverrides = remember(settingsState) { prefs.getTagOverrides() }
    val sourceFilterModes = remember(settingsState) { prefs.getSourceFilterModes() }
    var selectedTagIds by remember { mutableStateOf(emptySet<String>()) }
    val duplicateGroups by contactsVM.duplicateGroups.collectAsState()
    LaunchedEffect(tagFilteringEnabled) {
        if (!tagFilteringEnabled) selectedTagIds = emptySet()
    }

    BackHandler(enabled = bypassFilters) { onDismissBypass() }

    // Scroll direction tracking — branch on active scroll state
    var scrollingUp by remember { mutableStateOf(true) }
    LaunchedEffect(listState, gridState, viewMode) {
        if (viewMode == 1) {
            var previousIndex = gridState.firstVisibleItemIndex
            var previousOffset = gridState.firstVisibleItemScrollOffset
            snapshotFlow { gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset }
                .collect { (index, offset) ->
                    scrollingUp = if (index != previousIndex) {
                        index < previousIndex
                    } else {
                        offset < previousOffset
                    }
                    previousIndex = index
                    previousOffset = offset
                }
        } else {
            var previousIndex = listState.firstVisibleItemIndex
            var previousOffset = listState.firstVisibleItemScrollOffset
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (index, offset) ->
                    scrollingUp = if (index != previousIndex) {
                        index < previousIndex
                    } else {
                        offset < previousOffset
                    }
                    previousIndex = index
                    previousOffset = offset
                }
        }
    }

    val activeFirstIndex = if (viewMode == 1) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
    val showSearchBar = scrollingUp || activeFirstIndex == 0 || query.isNotBlank()

    BackHandler(enabled = selectedIds.isNotEmpty()) {
        selectedIds = emptySet()
    }

    val showButton by remember(viewMode) {
        derivedStateOf {
            if (viewMode == 1) gridState.firstVisibleItemIndex > 2
            else listState.firstVisibleItemIndex > 2
        }
    }

    val availableAccounts by contactsVM.availableAccounts.collectAsState()
    val unfilteredContactsState by contactsVM.unfilteredContacts.collectAsState()
    val filteredContactsState by contactsVM.filteredContacts.collectAsState()
    val contacts = if (bypassFilters) unfilteredContactsState else filteredContactsState

    // ── Persistent tag filter ────────────────────────────────────────────
    val persistentIncludeIds = remember(settingsState) { prefs.getPersistentTagIncludeIds() }
    val persistentExcludeIds = remember(settingsState) { prefs.getPersistentTagExcludeIds() }

    val contactLabelsMap = remember(contacts, providerCtx, tagOverrides) {
        labelEngine.computeAllLabels(contacts, providerCtx, tagOverrides)
    }

    val persistentFiltered = remember(contacts, persistentIncludeIds, persistentExcludeIds, contactLabelsMap, bypassFilters) {
        if (bypassFilters || (persistentIncludeIds.isEmpty() && persistentExcludeIds.isEmpty())) contacts
        else contacts.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            val labelIds = labels.map { it.id }.toSet()
            val includeOk = persistentIncludeIds.isEmpty() || persistentIncludeIds.any { it in labelIds }
            val excludeOk = persistentExcludeIds.isEmpty() || persistentExcludeIds.none { it in labelIds }
            includeOk && excludeOk
        }
    }

    val tagSourceMap = remember(contactLabelsMap) {
        val map = mutableMapOf<String, LabelSource>()
        contactLabelsMap.values.forEach { labels ->
            labels.forEach { label -> map.putIfAbsent(label.id, label.source) }
        }
        map as Map<String, LabelSource>
    }

    val tagFilteredContacts = remember(persistentFiltered, selectedTagIds, contactLabelsMap, sourceFilterModes, tagSourceMap) {
        if (selectedTagIds.isEmpty()) persistentFiltered
        else {
            val tagsBySource = selectedTagIds.groupBy { tagSourceMap[it] ?: LabelSource.GROUP }
            persistentFiltered.filter { contact ->
                val labelIds = (contactLabelsMap[contact.id] ?: emptyList()).map { it.id }.toSet()
                tagsBySource.all { (source, tagIds) ->
                    val mode = sourceFilterModes[source] ?: SourceFilterMode.OR
                    when (mode) {
                        SourceFilterMode.AND -> tagIds.all { it in labelIds }
                        SourceFilterMode.OR, SourceFilterMode.EXCLUSIVE -> tagIds.any { it in labelIds }
                        SourceFilterMode.OFF -> true
                    }
                }
            }
        }
    }

    LaunchedEffect(tagFilteredContacts.size) {
        onDisplayedCountChange?.invoke(tagFilteredContacts.size)
    }

    val selectedSourcesWithExclusive = remember(selectedTagIds, tagSourceMap, sourceFilterModes) {
        selectedTagIds
            .mapNotNull { tagSourceMap[it] }
            .filter { sourceFilterModes[it] == SourceFilterMode.EXCLUSIVE }
            .toSet()
    }

    val contactTags = remember(tagFilteredContacts, providerCtx, selectedTagIds, tagOverrides, sourceFilterModes, selectedSourcesWithExclusive) {
        data class TagInfo(val displayName: String, val source: LabelSource, var count: Int)
        val tagCounts = mutableMapOf<String, TagInfo>()
        tagFilteredContacts.forEach { contact ->
            labelEngine.computeLabelsForContact(contact, providerCtx, tagOverrides).forEach { label ->
                val existing = tagCounts[label.id]
                if (existing != null) existing.count++
                else tagCounts[label.id] = TagInfo(label.displayName, label.source, 1)
            }
        }
        tagCounts.entries
            .map { (id, info) -> ContactTag(id, info.displayName, info.count, info.source) }
            .filter { tag ->
                tag.id !in selectedTagIds &&
                tag.count >= 2 &&
                sourceFilterModes[tag.source] != SourceFilterMode.OFF &&
                tag.source !in selectedSourcesWithExclusive
            }
            .sortedByDescending { it.count }
    }

    val selectedTags = remember(contacts, selectedTagIds, providerCtx, tagOverrides, tagSourceMap) {
        if (selectedTagIds.isEmpty()) emptyList()
        else {
            val tagInfo = mutableMapOf<String, Pair<String, LabelSource>>()
            contacts.forEach { contact ->
                labelEngine.computeLabelsForContact(contact, providerCtx, tagOverrides).forEach { label ->
                    if (label.id in selectedTagIds) tagInfo.putIfAbsent(label.id, label.displayName to label.source)
                }
            }
            selectedTagIds.mapNotNull { id -> tagInfo[id]?.let { (name, source) -> ContactTag(id, name, 0, source) } }
        }
    }

    val isSelecting = selectedIds.isNotEmpty()
    val allSelected = tagFilteredContacts.isNotEmpty() && selectedIds.size >= tagFilteredContacts.size

    val batchActionBar: @Composable () -> Unit = {
        BatchActionBar(
            selectedCount = selectedIds.size,
            onClear = { selectedIds = emptySet() },
            onSelectAll = if (contacts.isNotEmpty()) {
                {
                    selectedIds = if (allSelected) emptySet() else tagFilteredContacts.map { it.id }.toSet()
                }
            } else null,
            allSelected = allSelected,
            onDelete = {
                contactsVM.deleteContacts(selectedIds.toList())
                selectedIds = emptySet()
            },
            onMove = { account ->
                contactsVM.moveContacts(selectedIds.toList(), account)
                selectedIds = emptySet()
            },
            availableAccounts = availableAccounts
        )
    }

    LaunchedEffect(isSelecting, selectedIds.size, availableAccounts, allSelected) {
        onSelectionStateChange?.invoke(isSelecting, if (isSelecting) batchActionBar else null)
    }

    LaunchedEffect(duplicateGroups.size) {
        onTopBarActionsChange {
            FormaTonalIconButton(
                onClick = { navigator.navigate(ContactManagementScreenDestination) },
                icon = Icons.AutoMirrored.Outlined.MergeType,
                contentDescription = null,
                containerColor = if (duplicateGroups.isNotEmpty())
                    FormaDesign.colorScheme.errorContainer
                else
                    FormaDesign.colorScheme.surfaceContainerHigh,
                contentColor = if (duplicateGroups.isNotEmpty())
                    FormaDesign.colorScheme.onErrorContainer
                else
                    FormaDesign.colorScheme.onSurfaceVariant,
                iconSize = 18.dp,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            FormaTonalIconButton(
                onClick = { navigator.navigate(TagManagementScreenDestination) },
                icon = Icons.Outlined.Sell,
                contentDescription = null,
                containerColor = FormaDesign.colorScheme.surfaceContainerHigh,
                iconSize = 18.dp,
                modifier = Modifier.size(36.dp)
            )
        }
    }

    val avatarStyle = rememberHestiaAvatarStyle()

    CompositionLocalProvider(LocalHestiaAvatarStyle provides avatarStyle) {
        FormaScaffold(
            modifier = Modifier.fillMaxSize(),
        topBar = {
            AnimatedContent(
                targetState = isSelecting,
                transitionSpec = {
                    (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically())
                },
                label = "TopBarTransition"
            ) { selecting ->
                if (selecting) {
                    batchActionBar()
                } else {
                    AnimatedVisibility(
                        visible = showSearchBar,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormaSurface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(28.dp),
                                color = FormaDesign.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FormaIcon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = FormaDesign.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (query.isEmpty()) {
                                            FormaText(
                                                text = stringResource(R.string.search_contacts_hint),
                                                style = FormaDesign.typography.bodyLarge,
                                                color = FormaDesign.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                        BasicTextField(
                                            value = query,
                                            onValueChange = { query = it },
                                            singleLine = true,
                                            textStyle = FormaDesign.typography.bodyLarge.copy(
                                                color = FormaDesign.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(FormaDesign.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (query.isNotEmpty()) {
                                        FormaIconButton(
                                            onClick = { query = "" },
                                            icon = Icons.Default.Clear,
                                            modifier = Modifier.size(32.dp),
                                            contentDescription = stringResource(R.string.action_clear),
                                            iconSize = 18.dp
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            FormaTonalIconButton(
                                onClick = {
                                    viewMode = (viewMode + 1) % 2
                                    prefs.setContactsViewMode(viewMode)
                                },
                                icon = if (viewMode == 0) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                                contentDescription = if (viewMode == 0)
                                    stringResource(R.string.contacts_view_grid)
                                else
                                    stringResource(R.string.contacts_view_list),
                                containerColor = FormaDesign.colorScheme.surfaceContainerHigh,
                                iconSize = 18.dp,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            var showSortMenu by remember { mutableStateOf(false) }
                            Box {
                                FormaTonalIconButton(
                                    onClick = { showSortMenu = true },
                                    icon = Icons.Outlined.Sort,
                                    contentDescription = stringResource(R.string.sort_contacts),
                                    containerColor = if (sortMode != 0)
                                        FormaDesign.colorScheme.primaryContainer
                                    else
                                        FormaDesign.colorScheme.surfaceContainerHigh,
                                    iconSize = 18.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                                FormaDropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    val sortLabels = listOf(
                                        R.string.sort_alphabetical,
                                        R.string.sort_recently_added,
                                        R.string.sort_recently_viewed,
                                        R.string.sort_most_viewed
                                    )
                                    sortLabels.forEachIndexed { index, labelRes ->
                                        FormaDropdownMenuItem(
                                            text = { FormaText(stringResource(labelRes)) },
                                            leadingIcon = if (sortMode == index) {{
                                                FormaIcon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }} else null,
                                            onClick = {
                                                sortMode = index
                                                prefs.setInt("contacts_sort_mode", index)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            FormaTonalIconButton(
                                onClick = {
                                    sortAscending = !sortAscending
                                    prefs.setBoolean("contacts_sort_ascending", sortAscending)
                                },
                                icon = if (sortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                contentDescription = stringResource(
                                    if (sortAscending) R.string.sort_ascending else R.string.sort_descending
                                ),
                                containerColor = FormaDesign.colorScheme.surfaceContainerHigh,
                                iconSize = 18.dp,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        if (tagFilteringEnabled && (contactTags.isNotEmpty() || selectedTags.isNotEmpty())) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FormaFilterChip(
                                        label = stringResource(R.string.filter_all),
                                        selected = selectedTagIds.isEmpty(),
                                        onClick = { selectedTagIds = emptySet() },
                                        isAllFilter = true
                                    )
                                }
                                items(selectedTags) { tag ->
                                    FormaFilterChip(
                                        label = tag.displayName,
                                        selected = true,
                                        onClick = { selectedTagIds = selectedTagIds - tag.id }
                                    )
                                }
                                items(contactTags) { tag ->
                                    FormaFilterChip(
                                        label = tag.displayName,
                                        selected = false,
                                        onClick = { selectedTagIds = selectedTagIds + tag.id }
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedIds.isEmpty()) {
                val fabBottomPadding = LocalScrollToTopBottomPadding.current
                FormaFloatingActionButton(
                    onClick = {
                        navigator.navigate(ContactEditScreenDestination())
                    },
                    modifier = Modifier.padding(bottom = fabBottomPadding)
                ) {
                    FormaIcon(Icons.Default.PersonAdd, stringResource(R.string.action_add_contact))
                }
            }
        },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Box (
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Unfiltered mode banner
                if (bypassFilters) {
                    FormaSurface(
                        color = FormaDesign.colorScheme.tertiaryContainer,
                        contentColor = FormaDesign.colorScheme.onTertiaryContainer,
                        shape = RectangleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormaIcon(
                                Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            FormaText(
                                text = stringResource(R.string.unfiltered_mode_banner),
                                style = FormaDesign.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            FormaIconButton(
                                onClick = onDismissBypass,
                                icon = Icons.Default.Close,
                                modifier = Modifier.size(32.dp),
                                contentDescription = stringResource(R.string.action_close),
                                iconSize = 18.dp
                            )
                        }
                    }
                }

            ContactContent(
                navigator = navigator,
                isGranted = permState.allPermissionsGranted,
                onRequestPermission = { permState.launchMultiplePermissionRequest() },
                listState = listState,
                gridState = gridState,
                viewMode = viewMode,
                selectedIds = selectedIds,
                onToggleSelection = { id ->
                    selectedIds = if (selectedIds.contains(id)) {
                        selectedIds - id
                    } else {
                        selectedIds + id
                    }
                },
                query = query,
                selectedTagIds = selectedTagIds,
                contactLabelsMap = contactLabelsMap,
                sourceFilterModes = sourceFilterModes,
                tagSourceMap = tagSourceMap,
                bypassFilters = bypassFilters,
                sortMode = sortMode,
                sortAscending = sortAscending
            )
            } // end Column

            FormaScrollToTopButton(
                visible = showButton && selectedIds.isEmpty(),
                onClick = {
                    scope.launch {
                        if (viewMode == 1) gridState.animateScrollToItem(0)
                        else listState.animateScrollToItem(0)
                    }
                }
            )
        }
    }
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchActionBar(
    selectedCount: Int,
    onClear: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Account?) -> Unit,
    availableAccounts: List<Account>,
    onSelectAll: (() -> Unit)? = null,
    allSelected: Boolean = false
) {
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    FormaSurface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = FormaDesign.colorScheme.secondaryContainer,
        contentColor = FormaDesign.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FormaIconButton(
                onClick = onClear,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_clear_selection)
            )
            FormaText(
                text = pluralStringResource(R.plurals.selection_count_selected, selectedCount, selectedCount),
                style = FormaDesign.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            if (onSelectAll != null) {
                FormaIconButton(
                    onClick = onSelectAll,
                    icon = if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                    contentDescription = stringResource(
                        if (allSelected) R.string.action_select_none else R.string.action_select_all
                    )
                )
            }
            FormaIconButton(
                onClick = { showMoveDialog = true },
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                contentDescription = stringResource(R.string.content_desc_move)
            )
            FormaIconButton(
                onClick = { showDeleteConfirmDialog = true },
                icon = Icons.Default.Delete,
                contentDescription = stringResource(R.string.action_delete)
            )
        }
    }

    if (showDeleteConfirmDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                onDelete()
            },
            title = stringResource(R.string.contact_delete_dialog_title),
            message = pluralStringResource(R.plurals.selection_count_selected, selectedCount, selectedCount),
            confirmLabel = stringResource(R.string.action_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            icon = Icons.Default.Delete,
            isDestructive = true
        )
    }

    if (showMoveDialog) {
        FormaDialog(
            onDismissRequest = { showMoveDialog = false },
            title = stringResource(R.string.contact_move_to_storage),
            icon = Icons.AutoMirrored.Filled.DriveFileMove,
            dismissAction = FormaDialogAction(
                label = stringResource(R.string.action_cancel),
                onClick = { showMoveDialog = false }
            )
        ) {
            FormaListItem(
                headline = stringResource(R.string.label_local_memory),
                supporting = stringResource(R.string.contact_move_local_memory_supporting),
                leadingContent = {
                    FormaCircleBadge(
                        size = 40.dp,
                        color = FormaDesign.colorScheme.surfaceVariant
                    ) {
                        FormaIcon(Icons.Default.CloudOff, null, modifier = Modifier.size(20.dp))
                    }
                },
                onClick = {
                    onMove(null)
                    showMoveDialog = false
                }
            )

            availableAccounts.forEachIndexed { index, account ->
                FormaListItem(
                    headline = ContactUtils.getFriendlyAccountName(LocalContext.current, account),
                    supporting = account.name,
                    leadingContent = {
                        FormaCircleBadge(
                            size = 40.dp,
                            color = FormaDesign.colorScheme.surfaceVariant
                        ) {
                            FormaIcon(ContactUtils.getAccountIcon(account), null, modifier = Modifier.size(20.dp))
                        }
                    },
                    onClick = {
                        onMove(account)
                        showMoveDialog = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactContent(
    navigator: DestinationsNavigator,
    isGranted: Boolean,
    onRequestPermission: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    gridState: LazyGridState = rememberLazyGridState(),
    viewMode: Int = 0,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    query: String = "",
    selectedTagIds: Set<String> = emptySet(),
    contactLabelsMap: Map<String, List<SyntheticLabel>> = emptyMap(),
    sourceFilterModes: Map<LabelSource, SourceFilterMode> = emptyMap(),
    tagSourceMap: Map<String, LabelSource> = emptyMap(),
    bypassFilters: Boolean = false,
    sortMode: Int = 0,
    sortAscending: Boolean = true
) {
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val isContactCardEnabled = remember(settingsState) { prefs.isContactManagementCardEnabled() }

    val isLoading by contactsVM.isLoading.collectAsState()
    val unfilteredContactsForContent by contactsVM.unfilteredContacts.collectAsState()
    val filteredContactsForContent by contactsVM.filteredContacts.collectAsState()
    val allVmContacts = if (bypassFilters) unfilteredContactsForContent else filteredContactsForContent
    val filteredGroupedContacts by contactsVM.groupedContacts.collectAsState()
    val unfilteredGroupedContacts by contactsVM.unfilteredGroupedContacts.collectAsState()
    val allGroupedContacts = if (bypassFilters) unfilteredGroupedContacts else filteredGroupedContacts
    val duplicateGroups by contactsVM.duplicateGroups.collectAsState()

    val displayOrder = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0) }

    // Apply persistent tag filter inside ContactContent too
    val persistentIncludeIdsCC = remember(settingsState) { prefs.getPersistentTagIncludeIds() }
    val persistentExcludeIdsCC = remember(settingsState) { prefs.getPersistentTagExcludeIds() }

    val persistentFilteredCC = remember(allVmContacts, persistentIncludeIdsCC, persistentExcludeIdsCC, contactLabelsMap, bypassFilters) {
        if (bypassFilters || (persistentIncludeIdsCC.isEmpty() && persistentExcludeIdsCC.isEmpty())) allVmContacts
        else allVmContacts.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            val labelIds = labels.map { it.id }.toSet()
            val includeOk = persistentIncludeIdsCC.isEmpty() || persistentIncludeIdsCC.any { it in labelIds }
            val excludeOk = persistentExcludeIdsCC.isEmpty() || persistentExcludeIdsCC.none { it in labelIds }
            includeOk && excludeOk
        }
    }

    val tagFiltered = remember(persistentFilteredCC, selectedTagIds, contactLabelsMap, sourceFilterModes, tagSourceMap) {
        if (selectedTagIds.isEmpty()) persistentFilteredCC
        else {
            val tagsBySource = selectedTagIds.groupBy { tagSourceMap[it] ?: LabelSource.GROUP }
            persistentFilteredCC.filter { contact ->
                val labelIds = (contactLabelsMap[contact.id] ?: emptyList()).map { it.id }.toSet()
                tagsBySource.all { (source, tagIds) ->
                    val mode = sourceFilterModes[source] ?: SourceFilterMode.OR
                    when (mode) {
                        SourceFilterMode.AND -> tagIds.all { it in labelIds }
                        SourceFilterMode.OR, SourceFilterMode.EXCLUSIVE -> tagIds.any { it in labelIds }
                        SourceFilterMode.OFF -> true
                    }
                }
            }
        }
    }

    val queryFiltered = remember(tagFiltered, query, displayOrder) {
        if (query.isBlank()) tagFiltered
        else tagFiltered.filter { ContactUtils.matchesContact(it, query, displayOrder = displayOrder) }
    }

    val contacts = remember(queryFiltered, sortMode, sortAscending) {
        when (sortMode) {
            1 -> {
                val sorted = queryFiltered.sortedByDescending { it.id.toLongOrNull() ?: 0L }
                if (sortAscending) sorted.reversed() else sorted
            }
            2 -> {
                val sorted = queryFiltered.sortedByDescending { prefs.getContactLastViewed(it.id) }
                if (sortAscending) sorted.reversed() else sorted
            }
            3 -> {
                val sorted = queryFiltered.sortedByDescending { prefs.getContactViewCount(it.id) }
                if (sortAscending) sorted.reversed() else sorted
            }
            else -> if (sortAscending) queryFiltered else queryFiltered.reversed()
        }
    }
    val persistentFilterActive = persistentIncludeIdsCC.isNotEmpty() || persistentExcludeIdsCC.isNotEmpty()
    // Groups come from the VM so section headers always follow the sort order
    val groupedContacts = remember(contacts, allGroupedContacts, query, selectedTagIds, persistentFilterActive, sortMode, sortAscending) {
        if (sortMode != 0) return@remember null
        val base = when {
            query.isBlank() && selectedTagIds.isEmpty() && !persistentFilterActive -> allGroupedContacts
            else -> {
                val contactIds = contacts.map { it.id }.toSet()
                allGroupedContacts.mapValues { (_, list) ->
                    list.filter { it.id in contactIds }
                }.filterValues { it.isNotEmpty() }
            }
        }
        if (sortAscending) base
        else {
            val reversed = linkedMapOf<Char, List<Contact>>()
            base.entries.reversed().forEach { (k, v) -> reversed[k] = v.reversed() }
            reversed
        }
    }
    val isMerging by contactsVM.isMerging.collectAsState()
    val ownProfile by contactsVM.ownProfile.collectAsState()
    val isProfileSyncEnabled = remember(settingsState) { prefs.isOwnProfileSyncEnabled() }

    var showMergeAllDialog by remember { mutableStateOf(false) }

    LaunchedEffect(isGranted) {
        if (isGranted && allVmContacts.isEmpty()) {
            contactsVM.fetchContacts()
        }
    }

    val pullToRefreshState = rememberPullToRefreshState()

    val showTopCard = selectedIds.isEmpty() && isContactCardEnabled
    val topCardHeader: (@Composable () -> Unit)? = if (showTopCard || isProfileSyncEnabled) {
        {
            if (isProfileSyncEnabled && selectedIds.isEmpty()) {
                MeCard(
                    profile = ownProfile,
                    onClick = {
                        val profileId = ownProfile?.id
                        if (profileId != null) {
                            navigator.navigate(ContactDetailsScreenDestination(contactId = profileId))
                        } else {
                            navigator.navigate(ContactEditScreenDestination(isOwnProfile = true))
                        }
                    }
                )
            }
            if (showTopCard) {
                ContactManagementTopCard(
                    duplicateGroups = duplicateGroups,
                    isMerging = isMerging,
                    onOpenManagement = {
                        navigator.navigate(ContactManagementScreenDestination)
                    },
                    onMergeAll = {
                        showMergeAllDialog = true
                    },
                    onHideCard = {
                        prefs.setContactManagementCardEnabled(false)
                    }
                )
            }
        }
    } else null

    PullToRefreshBox(
        isRefreshing = isLoading && contacts.isNotEmpty(),
        onRefresh = { contactsVM.fetchContacts() },
        modifier = Modifier.fillMaxSize(),
        state = pullToRefreshState,
        indicator = {
            FormaPullToRefreshIndicator(
                state = pullToRefreshState,
                isRefreshing = isLoading && contacts.isNotEmpty()
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isGranted) {
                if (isLoading && contacts.isEmpty()) {
                    FormaFullScreenLoadingIndicator(modifier = Modifier.fillMaxSize())
                } else if (contacts.isEmpty()) {
                    EmptyContactsState()
                } else if (viewMode == 1) {
                    ContactGrid(
                        contacts = contacts,
                        navigator = navigator,
                        gridState = gridState,
                        selectedIds = selectedIds,
                        onToggleSelection = onToggleSelection,
                        displayOrder = displayOrder,
                        header = topCardHeader
                    )
                } else {
                    AZListScroll(
                        contacts = contacts,
                        navigator = navigator,
                        listState = listState,
                        selectedIds = selectedIds,
                        onToggleSelection = onToggleSelection,
                        grouped = groupedContacts,
                        header = topCardHeader,
                        showLargePhotos = false,
                        showAlphabetBar = sortMode == 0
                    )
                }
            } else {
                PermissionRequiredState(onRequestPermission)
            }
        }
    }

    if (showMergeAllDialog) {
        FormaConfirmationDialog(
            onDismissRequest = { showMergeAllDialog = false },
            onConfirm = {
                showMergeAllDialog = false
                contactsVM.mergeAllDuplicates()
            },
            title = stringResource(R.string.contact_management_merge_all_confirm_title),
            message = stringResource(R.string.contact_management_merge_all_confirm_msg, duplicateGroups.size),
            confirmLabel = stringResource(R.string.contact_management_merge_all),
            dismissLabel = stringResource(R.string.action_cancel),
            icon = Icons.AutoMirrored.Outlined.MergeType
        )
    }
}

@Composable
fun EmptyContactsState() {
    val roundness = LocalCardRoundness.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FormaSurface(
            baseCornerDp = 32,
            color = FormaDesign.colorScheme.surfaceContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FormaIcon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = FormaDesign.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        FormaText(
            text = stringResource(R.string.contacts_empty_title),
            style = FormaDesign.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        FormaText(
            text = stringResource(R.string.empty_state_try_clearing_filters),
            style = FormaDesign.typography.bodyMedium,
            color = FormaDesign.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
        )
    }
}

@Composable
fun PermissionRequiredState(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FormaSurface(
            shape = RoundedCornerShape(32.dp),
            color = FormaDesign.colorScheme.secondaryContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FormaIcon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = FormaDesign.colorScheme.onSecondaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        FormaText(
            modifier = Modifier.padding(horizontal = 32.dp),
            textAlign = TextAlign.Center,
            text = stringResource(R.string.contacts_permission_rationale),
            style = FormaDesign.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(32.dp))
        FormaActionButton(
            text = stringResource(R.string.action_grant_permission_lower),
            onClick = onRequestPermission
        )
    }
}

@Composable
fun ContactManagementTopCard(
    duplicateGroups: List<List<Contact>>,
    onOpenManagement: () -> Unit,
    onMergeAll: () -> Unit,
    modifier: Modifier = Modifier,
    isMerging: Boolean = false,
    onHideCard: (() -> Unit)? = null
) {
    val totalDuplicates = duplicateGroups.sumOf { it.size }
    val totalSets = duplicateGroups.size
    val hasDuplicates = duplicateGroups.isNotEmpty()

    FormaSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = FormaDesign.colorScheme.surfaceContainerHigh,
        border = if (hasDuplicates) {
            BorderStroke(1.dp, FormaDesign.colorScheme.error.copy(alpha = 0.35f))
        } else null
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onOpenManagement)
                .padding(14.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = if (hasDuplicates) FormaDesign.colorScheme.errorContainer.copy(alpha = 0.8f)
                            else FormaDesign.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    FormaIcon(
                        imageVector = if (hasDuplicates) Icons.AutoMirrored.Outlined.MergeType else Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (hasDuplicates) FormaDesign.colorScheme.onErrorContainer
                        else FormaDesign.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FormaText(
                            text = if (hasDuplicates) stringResource(R.string.contact_management_duplicates_title)
                            else stringResource(R.string.contact_management_card_clean),
                            style = FormaDesign.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasDuplicates) FormaDesign.colorScheme.error
                            else FormaDesign.colorScheme.onSurface
                        )
                        if (hasDuplicates) {
                            Spacer(modifier = Modifier.width(6.dp))
                            FormaSurface(
                                shape = RoundedCornerShape(8.dp),
                                color = FormaDesign.colorScheme.errorContainer,
                                contentColor = FormaDesign.colorScheme.onErrorContainer
                            ) {
                                FormaText(
                                    text = stringResource(R.string.loc_totalduplicates, totalDuplicates),
                                    style = FormaDesign.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    FormaText(
                        text = if (hasDuplicates) {
                            stringResource(R.string.contact_management_duplicates_found, totalDuplicates, totalSets)
                        } else {
                            stringResource(R.string.contact_management_card_clean_sub)
                        },
                        style = FormaDesign.typography.bodySmall,
                        color = FormaDesign.colorScheme.onSurfaceVariant
                    )
                }

                if (onHideCard != null) {
                    FormaIconButton(
                        onClick = onHideCard,
                        icon = Icons.Outlined.Close,
                        modifier = Modifier.size(32.dp),
                        contentDescription = stringResource(R.string.loc_dismiss),
                        contentColor = FormaDesign.colorScheme.onSurfaceVariant,
                        iconSize = 18.dp
                    )
                }
            }

            if (hasDuplicates) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaActionButton(
                        onClick = onOpenManagement,
                        text = stringResource(R.string.contact_management_card_review),
                        style = FormaActionButtonStyle.Outlined,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    )

                    FormaActionButton(
                        onClick = onMergeAll,
                        text = stringResource(R.string.contact_management_merge_all),
                        style = FormaActionButtonStyle.Filled,
                        loading = isMerging,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormaText(
                        text = stringResource(R.string.loc_manage_storage_tools),
                        style = FormaDesign.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = FormaDesign.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    FormaIcon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = FormaDesign.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactGrid(
    contacts: List<Contact>,
    navigator: DestinationsNavigator,
    gridState: LazyGridState,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    displayOrder: Int,
    header: (@Composable () -> Unit)? = null
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(108.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (header != null) {
            item(
                key = "grid_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                header()
            }
        }

        items(
            items = contacts,
            key = { it.id }
        ) { contact ->
            ContactGridCard(
                contact = contact,
                displayOrder = displayOrder,
                isSelected = selectedIds.contains(contact.id),
                onClick = {
                    if (selectedIds.isNotEmpty()) {
                        onToggleSelection(contact.id)
                    } else {
                        navigator.navigate(
                            ContactDetailsScreenDestination(contactId = contact.id)
                        )
                    }
                },
                onLongClick = { onToggleSelection(contact.id) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactGridCard(
    contact: Contact,
    displayOrder: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val roundness = LocalCardRoundness.current
    val cardShape = RoundedCornerShape(formaCornerDp(24, roundness))
    val avatarShape = RoundedCornerShape(formaCornerDp(24, roundness))

    val countryTint = net.meekorah.hestia.util.contactCountryTint(contact)
    val baseColor = if (isSelected)
        FormaDesign.colorScheme.secondaryContainer
    else if (countryTint != null)
        countryTint.compositeOver(FormaDesign.colorScheme.surfaceContainerLow)
    else
        FormaDesign.colorScheme.surfaceContainerLow

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = baseColor
        ),
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box {
                FormaSurface(
                    shape = avatarShape,
                    color = FormaDesign.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    FormaAvatar(
                        name = contact.name,
                        photoUri = contact.photoUri,
                        textStyle = FormaDesign.typography.headlineSmall,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(avatarShape),
                        shape = avatarShape
                    )
                }

                if (isSelected) {
                    FormaCircleBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd),
                        size = 24.dp,
                        color = FormaDesign.colorScheme.primary
                    ) {
                        FormaIcon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = FormaDesign.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else if (ConnectorRegistry.needsCompanion(contact.accountType)) {
                    FormaCircleBadge(
                        modifier = Modifier
                            .align(Alignment.BottomEnd),
                        size = 18.dp,
                        color = FormaDesign.colorScheme.tertiaryContainer
                    ) {
                        FormaIcon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = FormaDesign.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            FormaText(
                text = ContactUtils.formatContactName(contact, displayOrder),
                style = FormaDesign.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = FormaDesign.colorScheme.onSurface
            )
        }
    }
}
