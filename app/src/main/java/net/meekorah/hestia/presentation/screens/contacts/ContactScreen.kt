package net.meekorah.hestia.presentation.screens.contacts

import net.meekorah.forma.LocalCardRoundness
import net.meekorah.forma.shape.formaCornerDp

import androidx.compose.material.icons.outlined.MergeType
import net.meekorah.forma.component.FormaFloatingActionButton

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
import net.meekorah.forma.component.FormaTonalIconButton
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import net.meekorah.hestia.R
import net.meekorah.hestia.util.PreferenceManager
import net.meekorah.hestia.util.ContactUtils
import net.meekorah.hestia.presentation.components.AZListScroll
import net.meekorah.forma.component.FormaConfirmationDialog
import net.meekorah.forma.component.FormaDialog
import net.meekorah.forma.component.FormaDialogAction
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
import net.meekorah.hestia.domain.label.SyntheticLabelEngine
import net.meekorah.hestia.domain.label.ProviderContext
import net.meekorah.hestia.domain.label.SyntheticLabel
import net.meekorah.hestia.util.TagOverride
import net.meekorah.forma.component.FormaFilterChip
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.fragment.app.FragmentActivity
import java.util.concurrent.Executors

private data class ContactTag(
    val id: String,
    val displayName: String,
    val count: Int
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
    onSelectionStateChange: ((Boolean, (@Composable () -> Unit)?) -> Unit)? = null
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
    var viewMode by rememberSaveable { mutableIntStateOf(prefs.getContactsViewMode()) }
    val labelEngine = koinInject<SyntheticLabelEngine>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val webCommunities = remember(settingsState) { prefs.getWebCommunities() }
    val providerCtx = remember(webCommunities) { ProviderContext(webCommunities) }
    val tagFilteringEnabled = remember(settingsState) { prefs.isTagFilteringEnabled() }
    val tagOverrides = remember(settingsState) { prefs.getTagOverrides() }
    var selectedTagIds by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(tagFilteringEnabled) {
        if (!tagFilteringEnabled) selectedTagIds = emptySet()
    }

    // ── Unfiltered bypass mode (swipe-left → auth) ──────────────────────
    var bypassFilters by remember { mutableStateOf(false) }
    var triggerAuth by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 90.dp.toPx() }

    BackHandler(enabled = bypassFilters) { bypassFilters = false }

    val activity = LocalContext.current as? FragmentActivity
    val executor = remember { Executors.newSingleThreadExecutor() }

    LaunchedEffect(triggerAuth) {
        if (!triggerAuth || activity == null) return@LaunchedEffect
        triggerAuth = false

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.auth_unfiltered_title))
            .setSubtitle(activity.getString(R.string.auth_unfiltered_subtitle))
            .setAllowedAuthenticators(BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
            .build()

        // BiometricPrompt must be created & called on the main thread
        activity.runOnUiThread {
            val biometricPrompt = BiometricPrompt(activity, executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        bypassFilters = true
                    }
                }
            )
            biometricPrompt.authenticate(promptInfo)
        }
    }

    // Scroll direction tracking — branch on active scroll state
    var scrollingUp by remember { mutableStateOf(true) }
    LaunchedEffect(listState, gridState, viewMode) {
        if (viewMode == 2) {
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

    val activeFirstIndex = if (viewMode == 2) gridState.firstVisibleItemIndex else listState.firstVisibleItemIndex
    val showSearchBar = scrollingUp || activeFirstIndex == 0 || query.isNotBlank()

    BackHandler(enabled = selectedIds.isNotEmpty()) {
        selectedIds = emptySet()
    }

    val showButton by remember(viewMode) {
        derivedStateOf {
            if (viewMode == 2) gridState.firstVisibleItemIndex > 2
            else listState.firstVisibleItemIndex > 2
        }
    }

    val availableAccounts by contactsVM.availableAccounts.collectAsState()
    val allContactsState by contactsVM.allContacts.collectAsState()
    val filteredContactsState by contactsVM.filteredContacts.collectAsState()
    val contacts = if (bypassFilters) allContactsState else filteredContactsState

    // ── Persistent tag filter ────────────────────────────────────────────
    val persistentFilterMode = remember(settingsState) { prefs.getPersistentTagFilterMode() }
    val persistentFilterIds = remember(settingsState) { prefs.getPersistentTagFilterIds() }

    val contactLabelsMap = remember(contacts, providerCtx, tagOverrides) {
        labelEngine.computeAllLabels(contacts, providerCtx, tagOverrides)
    }

    val persistentFiltered = remember(contacts, persistentFilterMode, persistentFilterIds, contactLabelsMap, bypassFilters) {
        if (bypassFilters || persistentFilterMode == 0 || persistentFilterIds.isEmpty()) contacts
        else contacts.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            val hasMatchingTag = labels.any { it.id in persistentFilterIds }
            when (persistentFilterMode) {
                1 -> hasMatchingTag   // include
                2 -> !hasMatchingTag  // exclude
                else -> true
            }
        }
    }

    val tagFilteredContacts = remember(persistentFiltered, selectedTagIds, contactLabelsMap) {
        if (selectedTagIds.isEmpty()) persistentFiltered
        else persistentFiltered.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            selectedTagIds.all { tagId -> labels.any { it.id == tagId } }
        }
    }

    val contactTags = remember(tagFilteredContacts, providerCtx, selectedTagIds, tagOverrides) {
        val tagCounts = mutableMapOf<String, Pair<String, Int>>()
        tagFilteredContacts.forEach { contact ->
            labelEngine.computeLabelsForContact(contact, providerCtx, tagOverrides).forEach { label ->
                val existing = tagCounts[label.id]
                tagCounts[label.id] = Pair(label.displayName, (existing?.second ?: 0) + 1)
            }
        }
        tagCounts.entries
            .map { (id, pair) -> ContactTag(id, pair.first, pair.second) }
            .filter { it.id !in selectedTagIds && it.count >= 2 }
            .sortedByDescending { it.count }
    }

    val selectedTags = remember(contacts, selectedTagIds, providerCtx, tagOverrides) {
        if (selectedTagIds.isEmpty()) emptyList()
        else {
            val tagInfo = mutableMapOf<String, String>()
            contacts.forEach { contact ->
                labelEngine.computeLabelsForContact(contact, providerCtx, tagOverrides).forEach { label ->
                    if (label.id in selectedTagIds) tagInfo.putIfAbsent(label.id, label.displayName)
                }
            }
            selectedTagIds.mapNotNull { id -> tagInfo[id]?.let { name -> ContactTag(id, name, 0) } }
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

    val avatarStyle = rememberHestiaAvatarStyle()

    CompositionLocalProvider(LocalHestiaAvatarStyle provides avatarStyle) {
        Scaffold(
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
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (query.isEmpty()) {
                                            Text(
                                                text = stringResource(R.string.search_contacts_hint),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                        BasicTextField(
                                            value = query,
                                            onValueChange = { query = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (query.isNotEmpty()) {
                                        IconButton(
                                            onClick = { query = "" },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = stringResource(R.string.action_clear),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            FormaTonalIconButton(
                                onClick = {
                                    viewMode = (viewMode + 1) % 3
                                    prefs.setContactsViewMode(viewMode)
                                },
                                icon = when (viewMode) {
                                    0 -> Icons.AutoMirrored.Filled.ViewList
                                    1 -> Icons.Default.AccountBox
                                    else -> Icons.Default.GridView
                                },
                                contentDescription = when (viewMode) {
                                    0 -> stringResource(R.string.contacts_view_photo_list)
                                    1 -> stringResource(R.string.contacts_view_grid)
                                    else -> stringResource(R.string.contacts_view_list)
                                }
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
                    Icon(Icons.Default.PersonAdd, stringResource(R.string.action_add_contact))
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Box (
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .pointerInput(bypassFilters) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalX = 0f
                        var totalY = 0f
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val allUp = event.changes.all { !it.pressed }
                            event.changes.forEach { change ->
                                totalX += change.positionChange().x
                                totalY += change.positionChange().y
                            }
                            if (allUp) {
                                // Horizontal swipe left: totalX negative, predominantly horizontal
                                if (totalX < -swipeThresholdPx &&
                                    kotlin.math.abs(totalX) > kotlin.math.abs(totalY) * 1.5f &&
                                    !bypassFilters
                                ) {
                                    triggerAuth = true
                                }
                                break
                            }
                        }
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Unfiltered mode banner
                if (bypassFilters) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.unfiltered_mode_banner),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { bypassFilters = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_close),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                bypassFilters = bypassFilters
            )
            } // end Column

            FormaScrollToTopButton(
                visible = showButton && selectedIds.isEmpty(),
                onClick = {
                    scope.launch {
                        if (viewMode == 2) gridState.animateScrollToItem(0)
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Close, stringResource(R.string.action_clear_selection))
            }
            Text(
                text = pluralStringResource(R.plurals.selection_count_selected, selectedCount, selectedCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            if (onSelectAll != null) {
                IconButton(onClick = onSelectAll) {
                    Icon(
                        imageVector = if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                        contentDescription = stringResource(
                            if (allSelected) R.string.action_select_none else R.string.action_select_all
                        )
                    )
                }
            }
            IconButton(onClick = { showMoveDialog = true }) {
                Icon(Icons.AutoMirrored.Filled.DriveFileMove, stringResource(R.string.content_desc_move))
            }
            IconButton(onClick = { showDeleteConfirmDialog = true }) {
                Icon(Icons.Default.Delete, stringResource(R.string.action_delete))
            }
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
            Surface(
                onClick = {
                    onMove(null)
                    showMoveDialog = false
                },
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.CloudOff, null, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(
                            stringResource(R.string.label_local_memory),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.contact_move_local_memory_supporting),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            availableAccounts.forEachIndexed { index, account ->
                Surface(
                    onClick = {
                        onMove(account)
                        showMoveDialog = false
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(ContactUtils.getAccountIcon(account), null, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                ContactUtils.getFriendlyAccountName(LocalContext.current, account),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                account.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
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
    bypassFilters: Boolean = false
) {
    val contactsVM: ContactsViewModel = koinActivityViewModel()
    val prefs = koinInject<PreferenceManager>()
    val settingsState by prefs.settingsChanged.collectAsState()
    val isContactCardEnabled = remember(settingsState) { prefs.isContactManagementCardEnabled() }

    val isLoading by contactsVM.isLoading.collectAsState()
    val allContactsForContent by contactsVM.allContacts.collectAsState()
    val filteredContactsForContent by contactsVM.filteredContacts.collectAsState()
    val allVmContacts = if (bypassFilters) allContactsForContent else filteredContactsForContent
    val allGroupedContacts by contactsVM.groupedContacts.collectAsState()
    val duplicateGroups by contactsVM.duplicateGroups.collectAsState()

    val displayOrder = remember(settingsState) { prefs.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0) }

    // Apply persistent tag filter inside ContactContent too
    val persistentFilterModeCC = remember(settingsState) { prefs.getPersistentTagFilterMode() }
    val persistentFilterIdsCC = remember(settingsState) { prefs.getPersistentTagFilterIds() }

    val persistentFilteredCC = remember(allVmContacts, persistentFilterModeCC, persistentFilterIdsCC, contactLabelsMap, bypassFilters) {
        if (bypassFilters || persistentFilterModeCC == 0 || persistentFilterIdsCC.isEmpty()) allVmContacts
        else allVmContacts.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            val hasMatchingTag = labels.any { it.id in persistentFilterIdsCC }
            when (persistentFilterModeCC) {
                1 -> hasMatchingTag
                2 -> !hasMatchingTag
                else -> true
            }
        }
    }

    val tagFiltered = remember(persistentFilteredCC, selectedTagIds, contactLabelsMap) {
        if (selectedTagIds.isEmpty()) persistentFilteredCC
        else persistentFilteredCC.filter { contact ->
            val labels = contactLabelsMap[contact.id] ?: emptyList()
            selectedTagIds.all { tagId -> labels.any { it.id == tagId } }
        }
    }

    val contacts = remember(tagFiltered, query, displayOrder) {
        if (query.isBlank()) tagFiltered
        else tagFiltered.filter { ContactUtils.matchesContact(it, query, displayOrder = displayOrder) }
    }
    val groupedContacts = remember(contacts, allGroupedContacts, query, selectedTagIds) {
        if (query.isBlank() && selectedTagIds.isEmpty()) allGroupedContacts
        else {
            val contactIds = contacts.map { it.id }.toSet()
            allGroupedContacts.mapValues { (_, list) ->
                list.filter { it.id in contactIds }
            }.filterValues { it.isNotEmpty() }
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
                            navigator.navigate(ContactEditScreenDestination())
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
                } else if (viewMode == 2) {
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
                        showLargePhotos = viewMode == 1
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
            icon = Icons.Outlined.MergeType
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
        Surface(
            shape = RoundedCornerShape(formaCornerDp(32, roundness)),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(120.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.contacts_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.empty_state_try_clearing_filters),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(120.dp),
            shadowElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    modifier = Modifier.size(64.dp),
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            modifier = Modifier.padding(horizontal = 32.dp),
            textAlign = TextAlign.Center,
            text = stringResource(R.string.contacts_permission_rationale),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(24.dp),
            elevation = ButtonDefaults.buttonElevation(0.dp)
        ) {
            Text(stringResource(R.string.action_grant_permission_lower))
        }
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

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (hasDuplicates) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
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
                            color = if (hasDuplicates) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasDuplicates) Icons.Outlined.MergeType else Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = if (hasDuplicates) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (hasDuplicates) stringResource(R.string.contact_management_duplicates_title)
                            else stringResource(R.string.contact_management_card_clean),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasDuplicates) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                        if (hasDuplicates) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.loc_totalduplicates, totalDuplicates),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (hasDuplicates) {
                            stringResource(R.string.contact_management_duplicates_found, totalDuplicates, totalSets)
                        } else {
                            stringResource(R.string.contact_management_card_clean_sub)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (onHideCard != null) {
                    IconButton(
                        onClick = onHideCard,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.loc_dismiss),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (hasDuplicates) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onOpenManagement,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.contact_management_card_review),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Button(
                        onClick = onMergeAll,
                        enabled = !isMerging,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        if (isMerging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onError,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Outlined.MergeType,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.contact_management_merge_all),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.loc_manage_storage_tools),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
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
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 100.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected)
                MaterialTheme.colorScheme.secondaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainerLow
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
                Surface(
                    shape = avatarShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    FormaAvatar(
                        name = contact.name,
                        photoUri = contact.photoUri,
                        textStyle = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(avatarShape),
                        shape = avatarShape
                    )
                }

                if (isSelected) {
                    Surface(
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.BottomEnd),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = ContactUtils.formatContactName(contact, displayOrder),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
